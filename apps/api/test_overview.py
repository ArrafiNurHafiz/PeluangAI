import json

import httpx

from test_planning import HEADERS, api, approve, offer, proposal, session


def test_recovery_tool_only_sends_aggregates_and_does_not_release_work(api, monkeypatch):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 100, 10)
    plan = proposal(client, rid)
    approve(client, plan['id'], 'alice', 'owner')
    oid = client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                      headers={**HEADERS, 'Idempotency-Key': 'advice'}).json()['order_id']
    task = client.get(f'/api/v1/orders/{oid}').json()['tasks'][0]['id']
    path = '/api/v1/agent/recovery'
    monkeypatch.setenv('PELUANG_ASSISTANT', 'hermes')
    monkeypatch.setenv('HERMES_ORIGIN', 'https://bridge.example.org')
    monkeypatch.setenv('HERMES_API_KEY', 'test-only')
    sent = []
    responses = iter([502, 200, 502, 502])

    async def respond(transport, request):
        messages = json.loads(request.content)['messages']
        # The bridge requires explicit JSON mode in the prompt for json_object responses.
        if 'json' not in messages[0]['content'].lower():
            return httpx.Response(502)
        sent.append(json.loads(messages[1]['content']))
        status = next(responses)
        if status != 200:
            return httpx.Response(status)
        choice = {'finish_reason': 'stop', 'message': {'content': '{"focus":"capacity"}'}}
        return httpx.Response(200, json={'choices': [choice]})

    monkeypatch.setattr(httpx.AsyncHTTPTransport, 'handle_async_request', respond)
    session(client, 'outsider')
    assert client.post(path, json={'task_id': task}, headers=HEADERS).status_code == 403
    session(client, 'owner')
    assert client.post(path, json={'task_id': task, 'incident_id': 1}, headers=HEADERS).status_code == 422
    assert not sent
    result = client.post(path, json={'task_id': task}, headers=HEADERS).json()
    assert sent == [{'simulation': True, 'released_quantity': 100, 'shortage': 100, 'willing_shortage': 100,
                     'balance_idr': 0, 'delivery_possible': True}] * 2
    assert result['status'] == 'ok' and '100 box' in result['explanation']
    assert db.execute('SELECT reserved FROM slots').fetchone()['reserved'] == 100
    assert not db.execute('SELECT FROM incidents').fetchone()
    assert client.post(path, json={'task_id': task}, headers=HEADERS).json()['status'] == 'unavailable'
    assert len(sent) == 4
    monkeypatch.setenv('HERMES_API_KEY', '')
    assert client.post(path, json={'task_id': task}, headers=HEADERS).json()['status'] == 'unavailable'
    assert len(sent) == 4


def test_alerts_follow_current_version_and_accepted_work_only(api):
    client, db, ids, rid = api
    url = '/api/v1/overview'
    assert client.get(url).status_code == 401
    _, slot = offer(db, ids, rid, 'alice', 100, 10)
    plan = proposal(client, rid)
    session(client, 'alice')
    revised = client.post(f"/api/v1/proposals/{plan['id']}/offers", headers=HEADERS,
                          json={'slot_id': slot, 'rate_idr': 9}).json()['id']
    session(client, 'owner')
    alerts = client.get(url).json()['alerts']
    assert [(a['kind'], a['id']) for a in alerts] == [('offer', revised)]
    session(client, 'outsider')
    assert client.get(url).json() == {'alerts': [], 'impact': []}
    approve(client, revised, 'alice', 'owner')
    assert client.get(url).json()['alerts'][0]['kind'] == 'confirm'
    oid = client.post(f'/api/v1/proposals/{revised}/confirm',
                      headers={**HEADERS, 'Idempotency-Key': 'overview'}).json()['order_id']
    assert client.get(url).json() == {'alerts': [], 'impact': []}
    task = client.get(f'/api/v1/orders/{oid}').json()['tasks'][0]['id']
    session(client, 'alice')
    path = f'/api/v1/tasks/{task}/transition'
    assert client.post(path, json={'action': 'submit'}, headers=HEADERS).status_code == 200
    session(client, 'owner')
    assert client.get(url).json()['alerts'][0]['kind'] == 'inspect'
    assert client.post(path, json={'action': 'accept'}, headers=HEADERS).status_code == 200
    for name in ('owner', 'alice'):
        session(client, name)
        info = client.get(url).json()
        assert not info['alerts']
        assert info['impact'] == [{'role': 'buyer' if name == 'owner' else 'supplier', 'unit': 'box',
                                   'quantity': 100, 'value_idr': 900, 'providers': 1, 'recovered': 0,
                                   'on_time': 100, 'timed': 100}]
    session(client, 'outsider')
    assert client.get(url).json() == {'alerts': [], 'impact': []}


def test_expired_offer_is_not_an_actionable_alert(api):
    client, db, ids, rid = api
    offer(db, ids, rid, 'alice', 100, 10)
    proposal(client, rid)
    db.execute("UPDATE proposals SET expires_at=now()-interval '1 second'")
    assert client.get('/api/v1/overview').json()['alerts'][0]['kind'] == 'deadline'
    session(client, 'alice')
    assert not client.get('/api/v1/overview').json()['alerts']
