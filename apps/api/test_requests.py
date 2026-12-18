"""Request workflows use temporary tables in an isolated PostgreSQL session."""
import os
from datetime import UTC, datetime, timedelta, timezone

import psycopg
import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient
from psycopg.rows import dict_row
from pydantic import ValidationError

from main import User, current_user, database
from requests_api import RequestDraft, router
from test_planning import install_schema

HEADERS = {"Origin": "https://testserver", "X-Requested-With": "XMLHttpRequest"}


@pytest.fixture
def api(monkeypatch):
    dsn = os.environ.get("TEST_DATABASE_URL")
    if not dsn:
        pytest.skip("TEST_DATABASE_URL must point to an isolated PostgreSQL test database")
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    with psycopg.connect(dsn, row_factory=dict_row, autocommit=True) as db:
        install_schema(db)
        for name in ("buyer", "provider", "other"):
            db.execute("INSERT INTO users (username, password_hash) VALUES (%s, 'synthetic')", (name,))
        app = FastAPI()
        app.include_router(router)
        identity = {"username": "buyer"}
        app.dependency_overrides[database] = lambda: db
        app.dependency_overrides[current_user] = lambda: User(username=identity["username"], is_admin=False)
        with TestClient(app, base_url="https://testserver") as client:
            yield client, db, identity


def valid_request():
    start = datetime.now(UTC) + timedelta(days=2)
    return {"category": "Makanan", "region": "Bandung", "specification": "Halal",
            "unit": "kotak", "quantity": 300, "budget_idr": 3000000,
            "starts_at": start.isoformat(), "ends_at": (start + timedelta(hours=3)).isoformat(),
            "deadline": (start - timedelta(days=1)).isoformat(), "splittable": True}


def create_offer(db, request, *, capacity=200, reserved=50):
    asset = db.execute("INSERT INTO assets (name, unit) VALUES ('Dapur', 'kotak') RETURNING id").fetchone()["id"]
    provider = db.execute("SELECT id FROM users WHERE username = 'provider'").fetchone()["id"]
    db.execute("INSERT INTO asset_access VALUES (%s, %s)", (asset, provider))
    db.execute("INSERT INTO profiles (user_id, asset_id, category, region, specification, rate_idr) VALUES (%s, %s, 'makanan', 'bandung', 'halal', 10000)", (provider, asset))
    slot = db.execute("INSERT INTO slots (asset_id, starts_at, ends_at, capacity, reserved) VALUES (%s, %s, %s, %s, %s) RETURNING id",
                      (asset, request["starts_at"], request["ends_at"], capacity, reserved)).fetchone()["id"]
    return asset, slot


def active_plan(db, request_id):
    db.execute("""INSERT INTO proposals(request_id, version, status, request_snapshot, expires_at, total_idr, shortage)
                  SELECT id, 1, 'active', to_jsonb(r) - 'status', deadline, 0, quantity FROM requests r WHERE id=%s""",
               (request_id,))


def test_draft_validation_and_owner_visibility(api):
    client, _, who = api
    assert client.post("/api/v1/requests", json={}).status_code == 403
    created = client.post("/api/v1/requests", json={"category": " Makanan "}, headers=HEADERS)
    assert created.status_code == 201
    draft = created.json()
    assert draft["category"] == "Makanan" and "splittable" in draft["missing"]
    assert client.post(f"/api/v1/requests/{draft['id']}/publish", headers=HEADERS).status_code == 422
    assert client.get("/api/v1/requests").json()[0]["id"] == draft["id"]
    who["username"] = "other"
    assert client.get("/api/v1/requests").json() == []
    assert client.get(f"/api/v1/requests/{draft['id']}").status_code == 403
    assert client.put(f"/api/v1/requests/{draft['id']}", json=valid_request(), headers=HEADERS).status_code == 403
    who["username"] = "buyer"
    assert client.put(f"/api/v1/requests/{draft['id']}", json=valid_request(), headers=HEADERS).status_code == 200
    assert client.post(f"/api/v1/requests/{draft['id']}/publish", headers=HEADERS).json()["status"] == "published"
    assert client.put(f"/api/v1/requests/{draft['id']}", json={}, headers=HEADERS).status_code == 422


def test_request_owner_cannot_generate_provider_offer(api):
    client, db, who = api
    req = client.post("/api/v1/requests", json=valid_request(), headers=HEADERS).json()
    path = f"/api/v1/requests/{req['id']}"
    assert client.post(path + "/publish", headers=HEADERS).status_code == 200
    assert client.post(path + "/demo-offer", headers=HEADERS).status_code == 404
    assert client.post(path + "/demo-offer").status_code == 404
    assert db.execute("SELECT 1 FROM assets").fetchone() is None
    who["username"] = "provider"
    assert client.get("/api/v1/opportunities").json()["items"] == []


def test_opportunities_and_interest_respect_access_and_capacity(api):
    client, db, who = api
    payload = valid_request()
    request_id = client.post("/api/v1/requests", json=payload, headers=HEADERS).json()["id"]
    asset, slot = create_offer(db, payload)
    path = f"/api/v1/requests/{request_id}/interests/{slot}"
    assert client.post(f"/api/v1/requests/{request_id}/publish", headers=HEADERS).status_code == 200
    assert client.post(path, headers=HEADERS).status_code == 403
    who["username"] = "other"
    assert client.get("/api/v1/opportunities").json()["empty_reason"]
    assert client.post(path, headers=HEADERS).status_code == 403
    who["username"] = "provider"
    opportunities = client.get("/api/v1/opportunities").json()["items"]
    assert len(opportunities) == 1 and opportunities[0]["available"] == 150
    assert opportunities[0]["source"] == "internal" and not opportunities[0]["interested"]
    assert "owner_id" not in opportunities[0]
    assert client.post(path, headers=HEADERS).status_code == 201
    assert client.get("/api/v1/opportunities").json()["items"][0]["interested"]
    active_plan(db, request_id)
    assert client.delete(path, headers=HEADERS).status_code == 200
    assert db.execute("SELECT status FROM proposals").fetchone()["status"] == "invalid"
    assert client.delete(path, headers=HEADERS).status_code == 403
    db.execute("UPDATE slots SET reserved = capacity WHERE id = %s", (slot,))
    assert client.get("/api/v1/opportunities").json()["items"] == []
    assert client.post(path, headers=HEADERS).status_code == 409
    db.execute("UPDATE slots SET reserved = 0 WHERE id = %s", (slot,))
    db.execute("DELETE FROM asset_access WHERE asset_id = %s", (asset,))
    assert client.get("/api/v1/opportunities").json()["items"] == []
    assert client.post(path, headers=HEADERS).status_code == 403


def test_published_revision_invalidates_proposal_and_preserves_confirmation(api):
    client, db, _ = api
    payload = valid_request()
    request_id = client.post("/api/v1/requests", json=payload, headers=HEADERS).json()["id"]
    client.post(f"/api/v1/requests/{request_id}/publish", headers=HEADERS)
    active_plan(db, request_id)
    updated = client.put(f"/api/v1/requests/{request_id}", json={**payload, "quantity": 200}, headers=HEADERS)
    assert updated.status_code == 200 and updated.json()["quantity"] == 200
    assert db.execute("SELECT status FROM proposals").fetchone()["status"] == "invalid"
    db.execute("UPDATE requests SET status = 'confirmed' WHERE id = %s", (request_id,))
    assert client.put(f"/api/v1/requests/{request_id}", json=payload, headers=HEADERS).status_code == 409


def test_mismatched_or_partial_slots_do_not_create_opportunities(api):
    client, db, who = api
    payload = valid_request()
    request_id = client.post("/api/v1/requests", json=payload, headers=HEADERS).json()["id"]
    asset, slot = create_offer(db, payload)
    assert client.post(f"/api/v1/requests/{request_id}/publish", headers=HEADERS).status_code == 200
    who["username"] = "provider"
    path = f"/api/v1/requests/{request_id}/interests/{slot}"
    for field, wrong, correct in (
        ("category", "jasa", "makanan"), ("region", "Jakarta", "bandung"),
        ("specification", "berbeda", "halal"), ("rate_idr", None, 10000),
    ):
        db.execute(f"UPDATE profiles SET {field} = %s WHERE asset_id = %s", (wrong, asset))
        assert client.get("/api/v1/opportunities").json()["items"] == []
        assert client.post(path, headers=HEADERS).status_code == 403
        db.execute(f"UPDATE profiles SET {field} = %s WHERE asset_id = %s", (correct, asset))
    db.execute("UPDATE slots SET starts_at = starts_at + interval '1 second' WHERE id = %s", (slot,))
    assert client.get("/api/v1/opportunities").json()["items"] == []
    assert client.post(path, headers=HEADERS).status_code == 403
    db.execute("UPDATE slots SET starts_at = starts_at - interval '1 second' WHERE id = %s", (slot,))
    db.execute("UPDATE assets SET unit = 'porsi' WHERE id = %s", (asset,))
    assert client.get("/api/v1/opportunities").json()["items"] == []


def test_withdraw_after_access_revocation_invalidates_proposal(api):
    client, db, who = api
    payload = valid_request()
    request_id = client.post("/api/v1/requests", json=payload, headers=HEADERS).json()["id"]
    asset, slot = create_offer(db, payload)
    client.post(f"/api/v1/requests/{request_id}/publish", headers=HEADERS)
    who["username"] = "provider"
    path = f"/api/v1/requests/{request_id}/interests/{slot}"
    assert client.post(path, headers=HEADERS).status_code == 201
    active_plan(db, request_id)
    db.execute("DELETE FROM asset_access WHERE asset_id = %s", (asset,))
    assert client.delete(path, headers=HEADERS).status_code == 200
    assert db.execute("SELECT status FROM proposals").fetchone()["status"] == "invalid"


def test_rental_limit_uses_elapsed_time_and_rechecks_old_drafts(api):
    client, db, _ = api
    data = {**valid_request(), "unit": " HaRi ", "quantity": 1}
    start = datetime.fromisoformat(data["starts_at"])
    end = (start + timedelta(days=1)).astimezone(timezone(timedelta(hours=7)))
    data["ends_at"] = end.isoformat()
    created = client.post("/api/v1/requests", json=data, headers=HEADERS)
    assert created.status_code == 201
    path = f"/api/v1/requests/{created.json()['id']}"
    too_long = {**data, "ends_at": (end + timedelta(seconds=1)).isoformat()}
    assert client.post("/api/v1/requests", json=too_long, headers=HEADERS).status_code == 422
    assert client.put(path, json=too_long, headers=HEADERS).status_code == 422
    db.execute("UPDATE requests SET ends_at = ends_at + interval '1 second'")
    assert client.post(path + "/publish", headers=HEADERS).status_code == 422
    assert client.put(path, json=data, headers=HEADERS).status_code == 200
    assert client.post(path + "/publish", headers=HEADERS).status_code == 200
    assert client.put(path, json=too_long, headers=HEADERS).status_code == 422


def test_request_input_boundaries():
    for change in ({"quantity": 0}, {"quantity": 100001}, {"quantity": True},
                   {"budget_idr": 100000000001}, {"splittable": 1},
                   {"category": "  "}, {"region": "a\u0000b"},
                   {"starts_at": "2030-01-01T00:00:00"}):
        with pytest.raises(ValidationError):
            RequestDraft(**change)
    payload = valid_request()
    with pytest.raises(ValidationError):
        RequestDraft(**{**payload, "ends_at": payload["starts_at"]})
    with pytest.raises(ValidationError):
        RequestDraft(**{**payload, "deadline": payload["ends_at"]})
