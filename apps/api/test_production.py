"""FR-018/019: use the same isolated PostgreSQL and sessions as planning."""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from threading import Barrier

import pytest
from fastapi.testclient import TestClient

from requests_api import FIELDS
from test_planning import HEADERS, api, approve, concurrent_api, offer, proposal, session


STANDARD = ("Menu: Nasi ayam\nPorsi: 250 g\nKemasan: Kotak\nAcuan foto: Katalog A-12\n"
            "Halal: Wajib\nAlergi: Tanpa kacang\nSerah terima: Meja panitia")


def confirm(client, rid, *providers):
    plan = proposal(client, rid)
    approve(client, plan['id'], *providers, 'owner')
    result = client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                         headers={**HEADERS, 'Idempotency-Key': 'production'})
    assert result.status_code == 200, result.text
    return client.get(f"/api/v1/orders/{result.json()['order_id']}").json()


def test_standard_published_and_frozen_per_version(api):
    client, db, ids, rid = api
    session(client, 'owner')
    original = client.get(f'/api/v1/requests/{rid}').json()
    body = {key: original[key] for key in FIELDS}
    draft = client.post('/api/v1/requests', json={**body, 'quality_standard': STANDARD}, headers=HEADERS)
    assert draft.status_code == 201 and draft.json()['quality_standard'] == STANDARD
    path = f"/api/v1/requests/{draft.json()['id']}"
    assert client.post(path + '/publish', headers=HEADERS).json()['quality_standard'] == STANDARD
    offer(db, ids, draft.json()['id'], 'alice', 100, 5)
    old = proposal(client, draft.json()['id'])
    approve(client, old['id'], 'owner', 'alice')
    opportunities = client.get('/api/v1/opportunities').json()['items']
    assert next(row for row in opportunities if row['id'] == draft.json()['id'])['quality_standard'] == STANDARD
    plan_path = f"/api/v1/proposals/{old['id']}"
    assert client.get(plan_path).json()['quality_standard'] == STANDARD
    session(client, 'owner')
    # A full update by a legacy client must not erase new terms it does not know about.
    assert client.put(path, json=body, headers=HEADERS).json()['quality_standard'] == STANDARD
    assert client.get(plan_path).json()['can_confirm']
    revised = {**body, 'quality_standard': STANDARD.replace('250 g', '300 g')}
    assert client.put(path, json=revised, headers=HEADERS).status_code == 200
    history = client.get(plan_path).json()
    assert history['status'] == 'invalid' and history['quality_standard'] == STANDARD
    assert client.post(plan_path + '/confirm', headers={**HEADERS, 'Idempotency-Key': 'old'}).status_code == 409
    fresh = proposal(client, draft.json()['id'])
    assert fresh['quality_standard'] == revised['quality_standard']
    assert fresh['decisions'] == [] and not fresh['can_confirm']
    assert client.put(path, json={**body, 'quality_standard': None}, headers=HEADERS).json()['quality_standard'] is None
    assert client.get(f"/api/v1/proposals/{fresh['id']}").json()['status'] == 'invalid'


@pytest.mark.parametrize('bad', [' ', 'a\x00b', 'a' * 4001])
def test_bad_standard_cannot_replace_published_terms(api, bad):
    client, _, _, rid = api
    session(client, 'owner')
    path = f'/api/v1/requests/{rid}'
    row = client.get(path).json()
    body = {key: row[key] for key in FIELDS}
    assert client.put(path, json={**body, 'quality_standard': bad}, headers=HEADERS).status_code == 422
    assert client.get(path).json() == row


def test_progress_is_ordered_timestamped_and_participant_scoped(api):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 50, 5)
    offer(db, ids, rid, 'bob', 50, 5)
    order = confirm(client, rid, 'alice', 'bob')
    task = next(t for t in order['tasks'] if t['provider_id'] == ids['alice'])
    path = f"/api/v1/tasks/{task['id']}/progress"
    stages = ['ingredients', 'cooking', 'packing', 'ready', 'in_transit']
    for name in ('owner', 'bob', 'outsider'):
        session(client, name)
        assert client.post(path, json={'stage': stages[0]}, headers=HEADERS).status_code == 403
    session(client, 'alice')
    assert client.post(path, json={'stage': stages[0]}).status_code == 403
    assert client.post(path, json={'stage': 'cooking'}, headers=HEADERS).status_code == 409
    assert client.post(path, json={'stage': 'ingredients', 'recorded_at': 'fake'}, headers=HEADERS).status_code == 422
    for stage in stages:
        result = client.post(path, json={'stage': stage}, headers=HEADERS)
        assert result.status_code == 201, result.text
        assert [t['stage'] for t in result.json()['tasks']] == [stage]
    for stage in ('in_transit', 'ready'):
        assert client.post(path, json={'stage': stage}, headers=HEADERS).status_code == 409
    session(client, 'owner')
    tasks = client.get(f"/api/v1/orders/{order['id']}").json()['tasks']
    checkpoints = next(t for t in tasks if t['id'] == task['id'])['checkpoints']
    assert [c['stage'] for c in checkpoints] == stages
    times = [datetime.fromisoformat(c['recorded_at']) for c in checkpoints]
    assert times == sorted(times) and times[0].tzinfo is not None
    session(client, 'bob')
    assert client.get('/api/v1/orders').json()[0]['tasks'][0]['checkpoints'] == []


@pytest.mark.parametrize('blocked_by', ['incident', 'rental'])
def test_progress_cannot_bypass_an_incident_or_relabel_a_rental(api, blocked_by):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 100, 5)
    if blocked_by == 'rental':
        db.execute("UPDATE requests SET unit='hari', quantity=1 WHERE id=%s", (rid,))
        db.execute("UPDATE assets SET unit='hari'")
        db.execute("UPDATE slots SET capacity=1")
    order = confirm(client, rid, 'alice')
    path = f"/api/v1/tasks/{order['tasks'][0]['id']}"
    if blocked_by == 'incident':
        case = {'description': 'Kompor rusak', 'completed_quantity': 0, 'resolution': 'Lepas seluruh bagian'}
        assert client.post(path + '/incidents', json=case, headers=HEADERS).status_code == 201
    session(client, 'alice')
    assert client.post(path + '/progress', json={'stage': 'ingredients'}, headers=HEADERS).status_code == 409
    task = client.get('/api/v1/orders').json()[0]['tasks'][0]
    assert task['stage'] == 'pending' and not task['checkpoints']


def test_deadline_warns_without_releasing_or_assuming_cancellation(api):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 100, 5)
    order = confirm(client, rid, 'alice')
    path = f"/api/v1/tasks/{order['tasks'][0]['id']}"

    def task(remaining):
        db.execute("""UPDATE proposals SET request_snapshot=request_snapshot || jsonb_build_object(
                      'starts_at', now()-interval '1 hour', 'ends_at', now()+%s * interval '1 minute')
                      WHERE id=%s""", (remaining, order['proposal_id']))
        return client.get(f"/api/v1/orders/{order['id']}").json()['tasks'][0]

    assert order['tasks'][0]['warning'] is None
    assert task(60)['warning'] == 'unreported'
    late = task(-5)
    assert late['warning'] == 'overdue_unreported' and late['status'] == 'assigned' and late['released'] == 0
    session(client, 'alice')
    assert client.post(path + '/progress', json={'stage': 'ingredients'}, headers=HEADERS).status_code == 201
    assert task(15)['warning'] == 'due_soon'
    assert task(-5)['warning'] == 'overdue'
    submitted = client.post(path + '/transition', json={'action': 'submit'}, headers=HEADERS).json()['tasks'][0]
    assert submitted['submitted_at'] and submitted['warning'] == 'submitted_late'
    assert client.post(path + '/progress', json={'stage': 'cooking'}, headers=HEADERS).status_code == 409
    session(client, 'owner')
    accepted = client.post(path + '/transition', json={'action': 'accept'}, headers=HEADERS).json()['tasks'][0]
    assert accepted['warning'] is None and accepted['accepted_at'] and accepted['status'] == 'accepted'
    assert db.execute('SELECT reserved FROM slots').fetchone()['reserved'] == 100


def test_inspection_is_required_immutable_and_scoped_to_latest_submission(api):
    client, db, ids, rid = api
    db.execute('UPDATE requests SET quality_standard=%s WHERE id=%s', (STANDARD, rid))
    offer(db, ids, rid, 'alice', 100, 5)
    order = confirm(client, rid, 'alice')
    db.execute('UPDATE requests SET quality_standard=NULL WHERE id=%s', (rid,))
    path = f"/api/v1/tasks/{order['tasks'][0]['id']}/transition"

    def submit():
        session(client, 'alice')
        response = client.post(path, json={'action': 'submit'}, headers=HEADERS).json()
        assert response['quality_standard'] == STANDARD
        return response['tasks'][0]

    def decide(action, **fields):
        return client.post(path, json={'action': action, **fields}, headers=HEADERS)

    first = submit()
    checks = {'submitted_at': first['submitted_at'], 'received_quantity': 100, 'packaging_ok': True, 'standard_ok': True}
    for actor in ('alice', 'outsider'):
        session(client, actor)
        assert decide('accept', inspection=checks).status_code == 403
    session(client, 'owner')
    for action in ('accept', 'revise'):
        assert decide(action).status_code == 422
    for invalid in ({'received_quantity': True}, {'packaging_ok': 1}, {'standard_ok': 'yes'}):
        assert decide('accept', inspection={**checks, **invalid}).status_code == 422
    for failed in ({'received_quantity': 99}, {'packaging_ok': False}, {'standard_ok': False}):
        assert decide('accept', inspection={**checks, **failed}).status_code == 422
    assert decide('revise', inspection=checks).status_code == 422
    revision = decide('revise', inspection={**checks, 'packaging_ok': False, 'note': 'Kemasan bocor'}).json()
    assert revision['tasks'][0]['status'] == 'revision' and revision['tasks'][0]['accepted_at'] is None
    second = submit()
    assert [row['note'] for row in second['inspections']] == ['Kemasan bocor']
    assert second['submitted_at'] != first['submitted_at']
    session(client, 'owner')
    assert decide('accept', inspection=checks).status_code == 409
    checks['submitted_at'] = second['submitted_at']
    completed = decide('accept', inspection=checks).json()
    assert completed['status'] == 'completed'
    assert decide('accept', inspection=checks).status_code == 409
    session(client, 'alice')
    task = client.get('/api/v1/orders').json()[0]['tasks'][0]
    assert [row['passed'] for row in task['inspections']] == [False, True]
    assert task['inspections'][0]['packaging_ok'] is False
    assert task['inspections'][1]['received_quantity'] == 100
    assert datetime.fromisoformat(task['accepted_at']) >= datetime.fromisoformat(second['submitted_at'])


def test_concurrent_inspections_cannot_both_decide(concurrent_api):
    app, db, request_ids = concurrent_api
    db.execute('UPDATE requests SET quality_standard=%s WHERE id=%s', (STANDARD, request_ids[0]))
    with TestClient(app, base_url='https://testserver') as client:
        order = confirm(client, request_ids[0], 'alice')
        path = f"/api/v1/tasks/{order['tasks'][0]['id']}/transition"
        session(client, 'alice')
        task = client.post(path, json={'action': 'submit'}, headers=HEADERS).json()['tasks'][0]
    barrier = Barrier(2)

    def inspect(action):
        checks = {'submitted_at': task['submitted_at'], 'received_quantity': 100,
                  'packaging_ok': action == 'accept', 'standard_ok': True}
        with TestClient(app, base_url='https://testserver') as other:
            session(other, 'owner')
            barrier.wait(timeout=5)
            return other.post(path, json={'action': action, 'inspection': checks}, headers=HEADERS).status_code

    with ThreadPoolExecutor(max_workers=2) as pool:
        assert sorted(pool.map(inspect, ['accept', 'revise'])) == [200, 409]
    rows = db.execute('SELECT t.status, i.passed FROM tasks t JOIN task_inspections i ON t.id=i.task_id').fetchall()
    assert rows in ([{'status': 'accepted', 'passed': True}], [{'status': 'revision', 'passed': False}])
