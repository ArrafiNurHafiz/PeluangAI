"""Exercise the deployed FastAPI entry point with real sessions and independent transactions."""
import json
import os
import secrets
from concurrent.futures import ThreadPoolExecutor
from contextlib import ExitStack
from datetime import UTC, datetime, timedelta
from pathlib import Path
from threading import Barrier
from uuid import uuid4

import httpx
import psycopg
import pytest
from fastapi.testclient import TestClient
from psycopg import sql
from psycopg.conninfo import make_conninfo

import main
from main import hasher
from server import app

ORIGIN = 'https://testserver'
HEADERS = {'Origin': ORIGIN, 'X-Requested-With': 'XMLHttpRequest'}


@pytest.fixture
def participants(monkeypatch):
    dsn = os.getenv('TEST_DATABASE_URL')
    if not dsn:
        pytest.skip('TEST_DATABASE_URL must point to an isolated PostgreSQL database')
    schema = 'flow_' + uuid4().hex
    namespace = sql.Identifier(schema)
    monkeypatch.setenv('PUBLIC_ORIGIN', ORIGIN)
    monkeypatch.setenv('DATABASE_URL', make_conninfo(dsn, options=f'-csearch_path={schema}'))
    with psycopg.connect(dsn, autocommit=True) as db, ExitStack() as stack:
        db.execute(sql.SQL('CREATE SCHEMA {}').format(namespace))
        stack.callback(db.execute, sql.SQL('DROP SCHEMA {} CASCADE').format(namespace))
        db.execute(sql.SQL('SET search_path TO {}').format(namespace))
        for migration in sorted((Path(__file__).resolve().parents[2] / 'db').glob('[0-9][0-9][0-9]_*.sql')):
            db.execute(migration.read_text())
        password = secrets.token_urlsafe(24)
        db.execute("INSERT INTO users(username,password_hash,is_admin) VALUES ('admin',%s,true)",
                   (hasher.hash(password),))
        clients = {}
        for name in ('admin', 'buyer', 'dapur_a', 'dapur_b', 'dapur_c', 'dapur_d'):
            credentials = {'username': name, 'password': password}
            if name != 'admin':
                assert clients['admin'].post('/api/v1/admin/users', json=credentials).status_code == 201
            client = stack.enter_context(TestClient(app, base_url=ORIGIN, headers=HEADERS))
            assert client.post('/api/v1/auth/login', json=credentials).status_code == 200
            clients[name] = client
        yield clients, db


def test_guest_cannot_access_real_data_or_choose_an_unlisted_account(participants, monkeypatch):
    clients, db = participants
    path = '/api/v1/auth/guest'
    monkeypatch.delenv('PELUANG_DEMO', raising=False)
    with TestClient(app, base_url=ORIGIN, headers=HEADERS) as guest:
        assert guest.post(path, json={}).status_code == 404
        monkeypatch.setenv('PELUANG_DEMO', '1')
        schema = 'demo_' + uuid4().hex
        monkeypatch.setattr(main, 'DEMO_SCHEMA', schema)
        assert guest.post(path, json={}).status_code == 503
        assert guest.get('/api/v1/auth/me').status_code == 401
        assert guest.post(path, json={'username': 'admin'}).status_code == 422
        assert guest.post(path, json={'username': 'buyer'}).status_code == 422
        assert guest.post(path, json={'username': 'panitia', 'is_admin': True}).status_code == 422
        assert guest.post(path, json={}, headers={'Origin': 'https://wrong.example'}).status_code == 403
        assert clients['admin'].post(path, json={}).status_code == 409
        assert clients['admin'].get('/api/v1/auth/me').json()['is_admin']
        assert clients['buyer'].post('/api/v1/requests', json={'category': 'Pribadi'}).status_code == 201
        namespace = sql.Identifier(schema)
        db.execute(sql.SQL('CREATE SCHEMA {}').format(namespace))
        try:
            with db.transaction():
                db.execute(sql.SQL('SET LOCAL search_path TO {}').format(namespace))
                for migration in sorted((Path(__file__).resolve().parents[2] / 'db').glob('[0-9][0-9][0-9]_*.sql')):
                    db.execute(migration.read_text())
                db.execute("INSERT INTO users(username,password_hash) VALUES ('demo','!'), ('dapur_melati','!')")
                seed = (Path(__file__).resolve().parents[2] / 'db/demo_accounts.sql').read_text()
                for _ in range(2):
                    db.execute(seed.replace('SET LOCAL search_path TO peluang_demo;', f'SET LOCAL search_path TO {schema};'))
                assert db.execute('SELECT count(*) FROM requests').fetchone() == (1,)
            response = guest.post(path, json={})
            assert response.json() == {'username': 'demo', 'is_admin': False}
            assert 'Max-Age=1800' in response.headers['set-cookie']
            assert guest.get('/api/v1/auth/me').json() == response.json()
            assert guest.get('/api/v1/admin/users').status_code == 403
            assert guest.get('/api/v1/requests').json() == []
            assert guest.post('/api/v1/requests', json={'category': 'Latihan'}).status_code == 201
            assert guest.get('/api/v1/requests').json()[0]['category'] == 'Latihan'
            assert db.execute('SELECT category FROM requests').fetchall() == [('Pribadi',)]
            token = guest.cookies.get(main.SESSION_COOKIE)
            monkeypatch.setenv('PELUANG_DEMO', '0')
            assert guest.get('/api/v1/auth/me').status_code == 401
            monkeypatch.setenv('PELUANG_DEMO', '1')
            assert guest.post('/api/v1/auth/logout').status_code == 204
            guest.cookies.set(main.SESSION_COOKIE, token)
            assert guest.get('/api/v1/auth/me').status_code == 401
            assert clients['buyer'].get('/api/v1/auth/me').json()['username'] == 'buyer'

            with ExitStack() as stack:
                guests = {}
                for name in ('panitia', 'dapur_sari', 'dapur_rasa', 'dapur_nusa', 'dapur_laras', 'dapur_jaya', 'dapur_melati'):
                    client = stack.enter_context(TestClient(app, base_url=ORIGIN, headers=HEADERS))
                    assert client.post(path, json={'username': name}).json() == {'username': name, 'is_admin': False}
                    guests[name] = client
                for name, client in guests.items():
                    assert client.get('/api/v1/auth/me').json()['username'] == name
                    if name != 'panitia':
                        assert client.get('/api/v1/requests').json() == []
                buyer = guests['panitia']
                request, = buyer.get('/api/v1/requests').json()
                plan = buyer.post(f"/api/v1/requests/{request['id']}/proposals").json()
                assert sorted(a['quantity'] for a in plan['allocations']) == [100, 150, 150]
                proposal = f"/api/v1/proposals/{plan['id']}"
                assert guests['dapur_jaya'].post(proposal + '/decision', json={'approved': True}).status_code in (403, 404)
                for name in ('panitia', 'dapur_sari', 'dapur_rasa', 'dapur_nusa'):
                    assert guests[name].post(proposal + '/decision', json={'approved': True}).status_code == 200
                assert buyer.post(proposal + '/confirm', headers={'Idempotency-Key': 'demo-confirm'}).json()['order_id']
                db.execute(sql.SQL("UPDATE {}.users SET is_admin=true WHERE username='dapur_sari'").format(namespace))
                assert guests['dapur_sari'].get('/api/v1/auth/me').status_code == 401
                assert guests['dapur_nusa'].get('/api/v1/auth/me').status_code == 200
        finally:
            db.execute(sql.SQL('DROP SCHEMA {} CASCADE').format(namespace))


@pytest.mark.parametrize("expired", [True, False], ids=["expired", "confirmed"])
def test_demo_can_be_repeated_without_resetting_previous_work(participants, monkeypatch, expired):
    _, db = participants
    monkeypatch.setenv("PELUANG_DEMO", "1")
    schema = db.execute("SELECT current_schema()").fetchone()[0]
    monkeypatch.setattr(main, "DEMO_SCHEMA", schema)
    seed = (Path(__file__).resolve().parents[2] / "db/demo_accounts.sql").read_text()
    db.execute(seed.replace("SET LOCAL search_path TO peluang_demo;", f"SET LOCAL search_path TO {schema};"))
    (old_id,), = db.execute("SELECT id FROM requests").fetchall()
    path = "/api/v1/auth/guest"
    with TestClient(app, base_url=ORIGIN, headers=HEADERS) as buyer:
        assert buyer.post(path, json={"username": "panitia"}).status_code == 200
        assert len(buyer.get("/api/v1/requests").json()) == 1
        if expired:
            db.execute("UPDATE requests SET deadline=now() WHERE id=%s", (old_id,))
        else:
            plan = buyer.post(f"/api/v1/requests/{old_id}/proposals").json()
            proposal = f"/api/v1/proposals/{plan['id']}"
            assert buyer.post(proposal + "/decision", json={"approved": True}).status_code == 200
            for name in ("dapur_sari", "dapur_rasa", "dapur_nusa"):
                with TestClient(app, base_url=ORIGIN, headers=HEADERS) as provider:
                    assert provider.post(path, json={"username": name}).status_code == 200
                    assert provider.post(proposal + "/decision", json={"approved": True}).status_code == 200
            assert buyer.post(proposal + "/confirm", headers={"Idempotency-Key": "first-demo"}).status_code == 200
        original = buyer.get("/api/v1/requests").json()[0]
        if expired:
            # Abort the final write. The next login must not find a partial exercise.
            db.execute("""
                CREATE FUNCTION abort_demo() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE serialization_failure; END $$;
                CREATE TRIGGER abort_demo BEFORE INSERT ON interests
                FOR EACH ROW EXECUTE FUNCTION abort_demo()
            """)
            with TestClient(app, base_url=ORIGIN, headers=HEADERS) as failed:
                assert failed.post(path, json={"username": "panitia"}).status_code == 409
                assert failed.get("/api/v1/auth/me").status_code == 401
            assert db.execute("SELECT count(*) FROM slots").fetchone() == (5,)
            assert buyer.get("/api/v1/requests").json() == [original]
            db.execute("DROP TRIGGER abort_demo ON interests")
        barrier = Barrier(2)

        def login():
            with TestClient(app, base_url=ORIGIN, headers=HEADERS) as participant:
                barrier.wait(timeout=5)
                assert participant.post(path, json={"username": "panitia"}).status_code == 200
                return participant.get("/api/v1/requests").json()

        with ThreadPoolExecutor(max_workers=2) as pool:
            first, second = [job.result(timeout=10) for job in [pool.submit(login), pool.submit(login)]]
        assert first == second
        fresh, previous = first
        assert previous == original and fresh["id"] != old_id
        assert fresh["status"] == "published" and fresh["quantity"] == 400
        assert datetime.fromisoformat(fresh["deadline"]) > datetime.now(UTC)
        assert not db.execute("""
            SELECT 1 FROM slots a JOIN slots b ON a.asset_id=b.asset_id AND a.id<b.id
            WHERE a.starts_at<b.ends_at AND a.ends_at>b.starts_at
        """).fetchone()
        monkeypatch.setenv("PELUANG_ASSISTANT", "hermes")
        monkeypatch.setenv("HERMES_ORIGIN", "https://bridge.example.org")
        monkeypatch.setenv("HERMES_API_KEY", secrets.token_urlsafe(16))

        async def model(transport, req):
            facts = json.loads(json.loads(req.content)["messages"][-1]["content"])
            if "splittable" in facts:
                assert facts == {"splittable": True}
                reply = {"tool": "search_candidates", "alternative": False}
            else:
                assert facts == {"missing": [], "count": 3}
                reply = {"missing": [], "advice": "review"}
            choice = {"finish_reason": "stop", "message": {"content": json.dumps(reply)}}
            return httpx.Response(200, json={"choices": [choice]})

        monkeypatch.setattr(httpx.AsyncHTTPTransport, "handle_async_request", model)
        analysis = buyer.post("/api/v1/agent/turn", json={"request_id": fresh["id"]}).json()
        assert analysis["action"] == "review" and "Rp4.375.000" in analysis["explanation"]
        assert "Rp625.000" in analysis["explanation"] and analysis["steps"][0]["result"] == "ok"
        assert db.execute("SELECT count(*) FROM proposals WHERE request_id=%s", (fresh["id"],)).fetchone() == (0,)
        result = buyer.post(f"/api/v1/requests/{fresh['id']}/proposals").json()
        assert result["shortage"] == 0 and result["total_idr"] == 4_375_000
        assert result["decisions"] == []
        assert db.execute("SELECT sum(reserved) FROM slots").fetchone()[0] == (0 if expired else 400)


def test_replan_requires_fresh_consent_then_fulfills_exactly_once(participants, monkeypatch):
    clients, db = participants
    admin, buyer = clients['admin'], clients['buyer']
    assert admin.get('/api/v1/ready').json() == {'ready': True}
    ids = {u['username']: u['id'] for u in admin.get('/api/v1/admin/users').json()}
    common = {'category': 'Katering', 'region': 'Bandung', 'specification': 'Nasi ayam'}
    start = datetime.now(UTC) + timedelta(days=2)
    interval = {'starts_at': start.isoformat(), 'ends_at': (start + timedelta(hours=2)).isoformat()}
    draft = buyer.post('/api/v1/requests', json={
        **common, **interval, 'unit': 'kotak', 'quantity': 300, 'budget_idr': 3_000_000,
        'deadline': (start - timedelta(days=1)).isoformat(), 'splittable': True,
    }).json()
    request = f"/api/v1/requests/{draft['id']}"
    assert buyer.post(request + '/publish').status_code == 200
    interests = {}
    for name, capacity in [('dapur_a', 150), ('dapur_b', 150), ('dapur_c', 100), ('dapur_d', 80)]:
        provider = clients[name]
        asset = admin.post('/api/v1/assets', json={'name': name, 'unit': 'kotak'}).json()['id']
        assert admin.put(f'/api/v1/assets/{asset}/access/{ids[name]}').status_code == 200
        assert provider.post('/api/v1/profiles', json={**common, 'asset_id': asset, 'rate_idr': 10_000}).status_code == 201
        slot = provider.post('/api/v1/slots', json={**interval, 'asset_id': asset, 'capacity': capacity}).json()['id']
        assert provider.get('/api/v1/opportunities').json()['items'][0]['available'] == capacity
        interests[name] = f'{request}/interests/{slot}'
        assert provider.post(interests[name]).status_code == 201

    def plan(expected):
        result = buyer.post(request + '/proposals').json()
        assert {a['provider_id']: a['quantity'] for a in result['allocations']} == {ids[k]: v for k, v in expected.items()}
        assert result['decisions'] == []
        return f"/api/v1/proposals/{result['id']}"

    def approve(path, *names):
        for name in names:
            assert clients[name].post(path + '/decision', json={'approved': True}).status_code == 200

    key = {'Idempotency-Key': 'android-retry'}
    original = plan({'dapur_a': 150, 'dapur_b': 150})
    approve(original, 'buyer', 'dapur_a', 'dapur_b')
    assert clients['dapur_b'].delete(interests['dapur_b']).status_code == 200
    assert buyer.post(original + '/confirm', headers=key).status_code == 409
    # Only the external model is simulated. The tool must use real, current eligibility.
    monkeypatch.setenv('PELUANG_ASSISTANT', '9router')
    monkeypatch.setenv('NINEROUTER_ORIGIN', 'https://router.example.org')
    monkeypatch.setenv('NINEROUTER_API_KEY', secrets.token_urlsafe(16))

    async def model(transport, req):
        assert str(req.url) == 'https://router.example.org/v1/chat/completions'
        last = json.loads(req.content)['messages'][-1]
        if last['role'] == 'user':
            choice = {'finish_reason': 'tool_calls', 'message': {'tool_calls': [{
                'id': 'lookup', 'type': 'function',
                'function': {'name': 'search_candidates', 'arguments': '{}'},
            }]}}
        else:
            assert last['role'] == 'tool' and json.loads(last['content'])['count'] == 3
            choice = {'finish_reason': 'stop', 'message': {'content': '{"missing":[],"advice":"review"}'}}
        return httpx.Response(200, json={'choices': [choice]})

    monkeypatch.setattr(httpx.AsyncHTTPTransport, 'handle_async_request', model)
    advice = buyer.post('/api/v1/agent/turn', json={'request_id': draft['id']}).json()
    assert advice['status'] == 'ok' and advice['steps'][0]['result'] == 'ok'
    assert {c['provider_id'] for c in advice['candidates']} == {ids[n] for n in ('dapur_a', 'dapur_c', 'dapur_d')}
    assert db.execute("SELECT count(*) FROM proposals WHERE status='active'").fetchone() == (0,)

    revised = plan({'dapur_a': 150, 'dapur_c': 100, 'dapur_d': 50})
    assert buyer.get(revised).json()['total_idr'] == 3_000_000
    approve(revised, 'buyer', 'dapur_c', 'dapur_d')
    assert buyer.post(revised + '/confirm', headers=key).status_code == 409
    assert clients['dapur_a'].delete(interests['dapur_a']).status_code == 200
    short = plan({'dapur_c': 100, 'dapur_d': 80})
    assert buyer.get(short).json()['shortage'] == 120
    approve(short, 'buyer', 'dapur_c', 'dapur_d')
    assert buyer.post(short + '/confirm', headers=key).status_code == 409
    assert db.execute('SELECT sum(reserved) FROM slots').fetchone() == (0,)

    assert clients['dapur_a'].post(interests['dapur_a']).status_code == 201
    providers = ('dapur_a', 'dapur_c', 'dapur_d')
    final = plan({'dapur_a': 150, 'dapur_c': 100, 'dapur_d': 50})
    approve(final, 'buyer', *providers)
    order_id = buyer.post(final + '/confirm', headers=key).json()['order_id']
    assert buyer.post(final + '/confirm', headers=key).json()['order_id'] == order_id
    assert db.execute('SELECT count(*),sum(quantity) FROM reservations').fetchone() == (3, 300)
    order = f'/api/v1/orders/{order_id}'
    assert clients['dapur_b'].get(order).status_code == 403
    for name in providers:
        provider = clients[name]
        task, = provider.get(order).json()['tasks']
        action = f"/api/v1/tasks/{task['id']}/transition"
        assert provider.post(action, json={'action': 'submit'}).status_code == 200
        assert buyer.post(action, json={'action': 'accept'}).status_code == 200
    assert buyer.get(order).json()['status'] == 'completed'
    assert buyer.post('/api/v1/auth/logout').status_code == 204
    assert buyer.get(order).status_code == 401
