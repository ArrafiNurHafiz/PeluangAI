"""Resource API tests use session-local PostgreSQL tables only."""
import os

import psycopg
import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient
from psycopg.rows import dict_row

from main import User, current_user, database
from profiles import router
from test_planning import install_schema

HEADERS = {"Origin": "https://testserver", "X-Requested-With": "XMLHttpRequest"}


@pytest.fixture
def api(monkeypatch):
    dsn = os.environ.get("TEST_DATABASE_URL")
    if not dsn:
        pytest.skip("TEST_DATABASE_URL must point to an isolated PostgreSQL test database")
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    with psycopg.connect(dsn, row_factory=dict_row) as db:
        install_schema(db)
        db.execute("INSERT INTO users (username, password_hash, is_admin) VALUES ('admin', 'x', true), ('member', 'x', false), ('other', 'x', false)")
        db.execute("INSERT INTO assets (name, unit) VALUES ('Oven', 'box')")
        db.commit()
        app = FastAPI()
        app.include_router(router)
        identity = {"user": User(username="admin", is_admin=True)}

        def test_db():
            with db.transaction():
                yield db

        app.dependency_overrides[database] = test_db
        app.dependency_overrides[current_user] = lambda: identity["user"]
        with TestClient(app, base_url="https://testserver") as client:
            yield client, db, identity


def test_access_profile_drafts_and_revocation(api):
    client, _, identity = api
    access = "/api/v1/assets/1/access/2"
    users = client.get("/api/v1/admin/users")
    assert users.status_code == 200
    assert users.json() == [
        {"id": 1, "username": "admin"},
        {"id": 2, "username": "member"},
        {"id": 3, "username": "other"},
    ]
    assert client.put("/api/v1/assets/1/access/999", headers=HEADERS).status_code == 404
    assert client.put(access).status_code == 403
    assert client.put(access, headers=HEADERS).json() == {"asset_id": 1, "user_id": 2}
    identity["user"] = User(username="member", is_admin=False)
    assert client.get("/api/v1/admin/users").status_code == 403
    assert client.put("/api/v1/assets/1/access/3", headers=HEADERS).status_code == 403
    assert client.post("/api/v1/profiles", headers=HEADERS, json={"asset_id": 1, "rate_idr": -1}).status_code == 422
    created = client.post("/api/v1/profiles", headers=HEADERS, json={"asset_id": 1}).json()
    assert created["category"] is None and created["unit"] == "box"
    result = client.patch(f"/api/v1/profiles/{created['id']}", headers=HEADERS, json={"category": "Food", "rate_idr": 2500})
    assert result.json()["rate_idr"] == 2500
    identity["user"] = User(username="other", is_admin=False)
    assert client.get("/api/v1/profiles").json() == []
    assert client.patch(f"/api/v1/profiles/{created['id']}", headers=HEADERS, json={"rate_idr": 10}).status_code == 403
    identity["user"] = User(username="admin", is_admin=True)
    assert client.delete(access, headers=HEADERS).status_code == 204
    identity["user"] = User(username="member", is_admin=False)
    assert client.get("/api/v1/profiles").json() == []
    assert client.patch(f"/api/v1/profiles/{created['id']}", headers=HEADERS, json={"rate_idr": 10}).status_code == 403


def test_rental_slot_represents_one_physical_asset(api):
    client, db, identity = api
    db.execute("UPDATE assets SET unit='HARI'")
    db.commit()
    client.put("/api/v1/assets/1/access/2", headers=HEADERS)
    identity["user"] = User(username="member", is_admin=False)
    slot = {"starts_at": "2027-01-01T08:00:00Z", "ends_at": "2027-01-02T08:00:00Z", "capacity": 2}
    assert client.post("/api/v1/slots", headers=HEADERS, json={**slot, "asset_id": 1}).status_code == 422
    created = client.post("/api/v1/slots", headers=HEADERS, json={**slot, "asset_id": 1, "capacity": 1})
    assert created.status_code == 201
    assert client.patch(f"/api/v1/slots/{created.json()['id']}", headers=HEADERS, json=slot).status_code == 422
    assert client.get("/api/v1/slots?asset_id=1").json()[0]["capacity"] == 1
    updated = client.patch(f"/api/v1/slots/{created.json()['id']}", headers=HEADERS,
                           json={**slot, "capacity": 1, "ends_at": "2027-01-01T18:00:00Z"})
    assert updated.status_code == 200 and updated.json()["capacity"] == 1


def test_slots_overlap_boundaries_reserved_and_access(api):
    client, db, identity = api
    client.put("/api/v1/assets/1/access/2", headers=HEADERS)
    identity["user"] = User(username="member", is_admin=False)
    slot = {"asset_id": 1, "starts_at": "2027-01-01T08:00:00Z", "ends_at": "2027-01-01T10:00:00Z", "capacity": 20}
    created = client.post("/api/v1/slots", headers=HEADERS, json=slot)
    assert created.status_code == 201
    assert client.post("/api/v1/slots", headers=HEADERS, json={**slot, "starts_at": "2027-01-01T09:00:00Z", "ends_at": "2027-01-01T11:00:00Z"}).status_code == 409
    adjacent = {**slot, "starts_at": "2027-01-01T10:00:00Z", "ends_at": "2027-01-01T11:00:00Z"}
    assert client.post("/api/v1/slots", headers=HEADERS, json=adjacent).status_code == 201
    assert client.post("/api/v1/slots", headers=HEADERS, json={**slot, "starts_at": "2027-01-01T08:00:00"}).status_code == 422
    db.execute("UPDATE slots SET reserved = 5 WHERE id = %s", (created.json()["id"],))
    db.commit()
    assert client.patch(f"/api/v1/slots/{created.json()['id']}", headers=HEADERS, json={k: v for k, v in slot.items() if k != 'asset_id'}).status_code == 409
    identity["user"] = User(username="other", is_admin=False)
    assert client.get("/api/v1/slots?asset_id=1").status_code == 403
