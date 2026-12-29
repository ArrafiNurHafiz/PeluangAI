"""FR-017: a recovery is a fresh, bounded request, never another whole order."""
from fastapi.testclient import TestClient

from test_planning import (HEADERS, api, approve, concurrent_api, offer, proposal, session,
                           simultaneous_confirmations)


def confirm(client, plan, key):
    session(client, 'owner')
    return client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                       headers={**HEADERS, 'Idempotency-Key': key})


def incident(client, task_id, completed, waive=False):
    session(client, 'owner')
    response = client.post(f'/api/v1/tasks/{task_id}/incidents', headers=HEADERS, json={
        'description': 'Dapur berhenti', 'resolution': 'Lepaskan sisanya',
        'completed_quantity': completed, 'waive_cost': waive,
    })
    assert response.status_code == 201
    return f"/api/v1/incidents/{response.json()['id']}"


def resolve(client, path, waive=False, provider='alice'):
    for name in ('owner', provider):
        session(client, name)
        if waive:
            # No implicit waiver for old clients, including the incident creator.
            assert client.post(path + '/approve', headers=HEADERS).status_code == 409
        result = client.post(path + '/approve', headers=HEADERS, json={'waive_cost': waive})
        assert result.status_code == 200
    session(client, 'owner')
    result = client.post(path + '/resolve', headers=HEADERS)
    assert result.status_code == 200
    return result.json()


def publish(client, path):
    response = client.post(path + '/recovery', headers=HEADERS)
    assert response.status_code == 201
    return response.json()['request_id']


def test_recover_only_released_portions_with_fresh_interest_and_consent(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET quantity=500,budget_idr=2600,quality_standard='Kemasan rapat' WHERE id=%s", (rid,))
    failed, failed_slot = offer(db, ids, rid, 'alice', 100, 5)
    offer(db, ids, rid, 'bob', 400, 5)
    original = proposal(client, rid)
    approve(client, original['id'], 'owner', 'alice', 'bob')
    oid = confirm(client, original, 'original').json()['order_id']
    tasks = {task['provider_id']: task for task in client.get(f'/api/v1/orders/{oid}').json()['tasks']}
    first, second = tasks[ids['alice']], tasks[ids['bob']]
    assert first['quantity'] == 100 and second['quantity'] == 400
    backup, slot = offer(db, ids, rid, 'outsider', 100, 6)
    # Another account on the failed kitchen cannot make it a backup.
    offer(db, ids, rid, 'bob', 100, 1, failed)
    simulation = f"/api/v1/tasks/{first['id']}/recovery"
    session(client, 'alice')
    assert client.get(simulation).status_code == 403
    session(client, 'owner')
    preview = client.get(simulation).json()
    assert preview['simulation'] and not preview['can_publish']
    assert (preview['retained_quantity'], preview['released_quantity']) == (400, 100)
    assert preview['estimated_idr'] == 600 and preview['balance_idr'] == -500
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] == 500
    assert db.execute('SELECT count(*) AS n FROM requests').fetchone()['n'] == 1
    assert not db.execute('SELECT 1 FROM incidents').fetchone()

    path = incident(client, first['id'], 0, True)
    recovery = path + '/recovery'
    assert client.post(recovery, headers=HEADERS).status_code == 409
    resolve(client, path, True)
    session(client, 'outsider')
    assert client.get(recovery).status_code == client.post(recovery, headers=HEADERS).status_code == 403
    session(client, 'owner')
    db.execute("UPDATE requests SET deadline=now()-interval '1 hour' WHERE id=%s", (rid,))
    view = client.get(recovery).json()
    assert (view['old_cost_idr'], view['waived_idr'], view['remaining_idr']) == (2500, 500, 600)
    assert view['change_idr'] == 100 and view['balance_idr'] == view['shortage'] == 0
    assert [(c['asset_id'], c['interested']) for c in view['candidates']] == [(backup, False)]
    assert client.post(recovery, headers=HEADERS, json={'quantity': 500}).status_code == 422
    replacement = publish(client, path)
    assert client.post(recovery, headers=HEADERS).status_code == 409
    request = f'/api/v1/requests/{replacement}'
    linked = client.get(request).json()
    assert linked['quantity'] == 100 and linked['budget_idr'] == 600 and linked['status'] == 'published'
    assert linked['quality_standard'] == 'Kemasan rapat' and linked['deadline'] == linked['starts_at']
    assert client.put(request, headers=HEADERS, json={'quantity': 101}).status_code == 409
    short = proposal(client, replacement)
    assert short['shortage'] == 100 and not short['allocations']
    assert confirm(client, short, 'not-ready').status_code == 409
    session(client, 'bob')
    assert client.post(f'{request}/interests/{failed_slot}', headers=HEADERS).status_code == 403
    session(client, 'outsider')
    assert client.post(f'{request}/interests/{slot}', headers=HEADERS).status_code == 201
    new = proposal(client, replacement)
    assert not new['decisions'] and new['total_idr'] == 600
    approve(client, new['id'], 'outsider')
    assert confirm(client, new, 'missing-consent').status_code == 409
    approve(client, new['id'], 'owner')
    new_id = confirm(client, new, 'rescue').json()['order_id']
    assert confirm(client, new, 'rescue').json()['order_id'] == new_id
    assert confirm(client, new, 'again').status_code == 409
    assert client.get(recovery).json()['recovery_order_id'] == new_id
    fresh, = client.get(f'/api/v1/orders/{new_id}').json()['tasks']
    for name, task in [('bob', second), ('outsider', fresh)]:
        route = f"/api/v1/tasks/{task['id']}/transition"
        session(client, name)
        submitted, = client.post(route, headers=HEADERS, json={'action': 'submit'}).json()['tasks']
        session(client, 'owner')
        check = {'submitted_at': submitted['submitted_at'], 'received_quantity': task['quantity'],
                 'packaging_ok': True, 'standard_ok': True}
        assert client.post(route, headers=HEADERS, json={'action': 'accept', 'inspection': check}).status_code == 200
    assert db.execute("SELECT sum(quantity) AS n FROM tasks WHERE status='accepted'").fetchone()['n'] == 500
    assert client.get(f'/api/v1/orders/{oid}').json()['status'] == 'completed'
    report, = client.get('/api/v1/overview').json()['impact']
    assert (report['quantity'], report['recovered'], report['value_idr'], report['providers']) == (500, 100, 2600, 2)
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] == 500


def test_partial_release_without_waiver_preserves_price_and_reports_shortage(api):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 100, 8)
    original = proposal(client, rid)
    approve(client, original['id'], 'owner', 'alice')
    oid = confirm(client, original, 'partial').json()['order_id']
    task, = client.get(f'/api/v1/orders/{oid}').json()['tasks']
    path = incident(client, task['id'], 40)
    assert client.post(path + '/approve', headers=HEADERS, json={'waive_cost': True}).status_code == 409
    resolve(client, path)
    assert db.execute('SELECT submitted_at FROM tasks').fetchone()['submitted_at'] is not None
    offer(db, ids, rid, 'bob', 20, 7)
    view = client.get(path + '/recovery').json()
    assert (view['remaining_idr'], view['waived_idr'], view['shortage']) == (200, 0, 40)
    replacement = publish(client, path)
    offer(db, ids, replacement, 'outsider', 60, 5)
    plan = proposal(client, replacement)
    assert (plan['quantity'], plan['over_budget_idr']) == (60, 100)
    approve(client, plan['id'], 'owner', 'outsider')
    assert confirm(client, plan, 'expensive').status_code == 409
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] == 40
    db.execute("UPDATE requests SET starts_at=now()-interval '1 hour', deadline=now()-interval '2 hours' WHERE id=%s", (rid,))
    later = incident(client, task['id'], 0)
    resolve(client, later)
    assert client.post(later + '/recovery', headers=HEADERS).status_code == 409


def test_failed_replacement_uses_root_budget_and_excludes_both_kitchens(api):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 100, 4)
    original = proposal(client, rid)
    approve(client, original['id'], 'owner', 'alice')
    oid = confirm(client, original, 'first-order').json()['order_id']
    failed, = client.get(f'/api/v1/orders/{oid}').json()['tasks']
    first = incident(client, failed['id'], 0)
    resolve(client, first)
    replacement = publish(client, first)
    _, slot = offer(db, ids, replacement, 'bob', 100, 6)
    plan = proposal(client, replacement)
    session(client, 'bob')
    signed = client.post(f"/api/v1/proposals/{plan['id']}/offers", headers=HEADERS,
                         json={'slot_id': slot, 'rate_idr': 5}).json()
    approve(client, signed['id'], 'owner', 'bob')
    replacement_id = confirm(client, signed, 'replacement').json()['order_id']
    task, = client.get(f'/api/v1/orders/{replacement_id}').json()['tasks']
    next_path = incident(client, task['id'], 20, True)
    resolve(client, next_path, True, 'bob')
    view = client.get(next_path + '/recovery').json()
    assert view['root_request_id'] == rid
    assert view['old_cost_idr'] == 900 and view['waived_idr'] == 400
    assert view['remaining_idr'] == 500 and view['retained_quantity'] == 20
    assert not view['candidates'] and view['shortage'] == 80
    another = publish(client, next_path)
    offer(db, ids, another, 'outsider', 80, 5)
    expired = proposal(client, another)
    approve(client, expired['id'], 'owner', 'outsider')
    db.execute("UPDATE proposals SET expires_at=now()-interval '1 second' WHERE id=%s", (expired['id'],))
    assert confirm(client, expired, 'expired').status_code == 409
    fresh = proposal(client, another)
    assert not fresh['decisions'] and confirm(client, fresh, 'not-approved').status_code == 409
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] == 20
    approve(client, fresh['id'], 'owner', 'outsider')
    assert confirm(client, fresh, 'approved').status_code == 200
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] == 100


def test_simulated_kitchen_loss_includes_its_other_pending_recovery(api):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 40, 5)
    _, healthy = offer(db, ids, rid, 'bob', 100, 6)
    original = proposal(client, rid)
    approve(client, original['id'], 'owner', 'alice', 'bob')
    oid = confirm(client, original, 'split').json()['order_id']
    tasks = {task['provider_id']: task for task in client.get(f'/api/v1/orders/{oid}').json()['tasks']}
    path = incident(client, tasks[ids['alice']]['id'], 0)
    resolve(client, path)
    replacement = publish(client, path)
    session(client, 'bob')
    assert client.post(f'/api/v1/requests/{replacement}/interests/{healthy}', headers=HEADERS).status_code == 201
    plan = proposal(client, replacement)
    approve(client, plan['id'], 'owner', 'bob')
    assert confirm(client, plan, 'fill').status_code == 200
    view = client.get(f"/api/v1/tasks/{tasks[ids['bob']]['id']}/recovery").json()
    assert view['retained_quantity'] == 0 and view['released_quantity'] == view['shortage'] == 100
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] == 100


def test_concurrent_recoveries_cannot_spend_the_same_family_budget(concurrent_api):
    app, db, (rid, _) = concurrent_api
    ids = {r['username']: r['id'] for r in db.execute('SELECT id,username FROM users')}
    with TestClient(app, base_url='https://testserver') as client:
        original = proposal(client, rid)
        approve(client, original['id'], 'owner', 'alice')
        oid = confirm(client, original, 'root').json()['order_id']
        task, = client.get(f'/api/v1/orders/{oid}').json()['tasks']
        plans = []
        for completed, released in [(60, 40), (0, 60)]:
            path = incident(client, task['id'], completed)
            resolve(client, path)
            replacement = publish(client, path)
            offer(db, ids, replacement, 'alice', released, 6)
            plan = proposal(client, replacement)
            assert plan['quantity'] == released and plan['budget_idr'] == 500
            approve(client, plan['id'], 'owner', 'alice')
            plans.append(plan['id'])
    outcomes = simultaneous_confirmations(app, db, plans, ['a', 'b'])
    assert sorted(status for status, _ in outcomes) == [200, 409]
    assert db.execute('SELECT count(*) AS n FROM orders').fetchone()['n'] == 2
    assert db.execute('SELECT sum(reserved) AS n FROM slots').fetchone()['n'] in (40, 60)
