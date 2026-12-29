"""The same menu contract applies during discovery, interest and planning."""
import pytest

from planning import eligible_candidates
from requests_api import FIELDS
from test_planning import HEADERS, api, offer, session


def test_normalized_menu_and_unit_leave_every_other_term_in_force(api):
    client, db, ids, rid = api
    asset, slot = offer(db, ids, rid, 'alice', 100, 10)
    db.execute("""UPDATE requests SET category='Katering', specification='Nasi kotak ayam tanpa kacang',
                  unit='kotak' WHERE id=%s""", (rid,))
    db.execute("UPDATE profiles SET category='katering', specification='Nasi BOX ayam tanpa kacang' WHERE asset_id=%s",
               (asset,))
    session(client, 'alice')
    path = f'/api/v1/requests/{rid}/interests/{slot}'
    assert [item['id'] for item in client.get('/api/v1/opportunities').json()['items']] == [rid]
    assert client.post(path, headers=HEADERS).status_code == 201
    assert [item['slot_id'] for item in eligible_candidates(db, rid, 'owner')] == [slot]
    for other in ('Nasi box ayam', 'Nasi box ayam dengan kacang', 'Nasi box ayam bakar tanpa kacang',
                  'Nasi box ikan tanpa kacang', 'Nasi box ayam tanpa telur'):
        db.execute('UPDATE profiles SET specification=%s WHERE asset_id=%s', (other, asset))
        assert client.get('/api/v1/opportunities').json()['items'] == []
        assert client.post(path, headers=HEADERS).status_code == 403
        assert eligible_candidates(db, rid, 'owner') == []


@pytest.mark.parametrize('category,unit', [('Katering', 'porsi'), ('Katering', 'paket'), ('Sewa', 'kotak')])
def test_box_is_not_a_portion_package_or_rental_alias(api, category, unit):
    client, db, ids, rid = api
    asset, _ = offer(db, ids, rid, 'alice', 100, 10)
    db.execute('UPDATE requests SET category=%s, unit=%s WHERE id=%s', (category, unit, rid))
    db.execute('UPDATE profiles SET category=%s WHERE asset_id=%s', (category, asset))
    assert eligible_candidates(db, rid, 'owner') == []


def test_chat_cannot_publish_even_a_complete_draft(api):
    client, db, _, rid = api
    session(client, 'owner')
    source = client.get(f'/api/v1/requests/{rid}').json()
    payload = {name: source[name] for name in FIELDS}
    path = '/api/v1/requests'
    response = client.post(path, json={**payload, 'status': 'published'}, headers=HEADERS)
    assert response.status_code == 422
    saved = client.post(path, json=payload, headers=HEADERS).json()
    assert saved['status'] == 'draft' and not saved['missing']
    publish = f"{path}/{saved['id']}/publish"
    session(client, 'alice')
    assert client.post(publish, headers=HEADERS).status_code == 403
    assert db.execute('SELECT status FROM requests WHERE id=%s', (saved['id'],)).fetchone()['status'] == 'draft'
    session(client, 'owner')
    assert client.post(publish, headers=HEADERS).json()['status'] == 'published'
