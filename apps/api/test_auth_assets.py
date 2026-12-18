"""Integration tests use temporary PostgreSQL tables, never application tables."""
import hashlib
import os
from pathlib import Path

import psycopg
import pytest
from fastapi.testclient import TestClient
from psycopg.rows import dict_row

import main
from main import app, database, hasher

TEST_PASSWORD = "a test password long enough"
NEW_PASSWORD = "different test password"
USERS_URL = "/api/v1/admin/users"
PASSWORD_URL = "/api/v1/auth/password"


@pytest.fixture(scope="module")
def password_hash():
    return hasher.hash(TEST_PASSWORD)


@pytest.fixture
def api(monkeypatch, password_hash):
    dsn = os.environ.get("TEST_DATABASE_URL")
    if not dsn:
        pytest.skip("TEST_DATABASE_URL must point to an isolated PostgreSQL test database")
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    with psycopg.connect(dsn, row_factory=dict_row, autocommit=True) as db:
        for migration in ("001_auth_assets.sql", "002_profiles.sql", "007_login_limits.sql"):
            schema = (Path(__file__).resolve().parents[2] / "db" / migration).read_text()
            db.execute(schema.replace("CREATE TABLE ", "CREATE TEMP TABLE "))
        for username, admin in (("admin", True), ("member", False)):
            db.execute("INSERT INTO users (username, password_hash, is_admin) VALUES (%s, %s, %s)",
                       (username, password_hash, admin))
        app.dependency_overrides[database] = lambda: db
        try:
            with TestClient(app, base_url="https://testserver") as client:
                yield client, db
        finally:
            app.dependency_overrides.clear()


HEADERS = {"Origin": "https://testserver", "X-Requested-With": "XMLHttpRequest"}


def login(client, username="admin", password=TEST_PASSWORD):
    return client.post("/api/v1/auth/login", json={"username": username, "password": password}, headers=HEADERS)


def test_removed_role_login_cannot_create_or_replace_sessions(api, monkeypatch):
    client, db = api
    monkeypatch.setenv("PUBLIC_ORIGIN", "http://localhost:3000")
    headers = {**HEADERS, "Origin": "http://localhost:3000"}
    path = "/api/v1/auth/demo"
    assert client.get(path).status_code == 404
    assert client.post(path, json={"role": "pemesan"}, headers=headers).status_code == 404
    assert client.get("/api/v1/auth/me").status_code == 401
    assert db.execute("SELECT 1 FROM sessions").fetchone() is None

    member = {"username": "member", "password": TEST_PASSWORD}
    assert client.post("/api/v1/auth/login", json=member, headers=headers).status_code == 200
    token = client.cookies.get(main.SESSION_COOKIE)
    assert client.post(path, json={"role": "penyedia"}, headers=headers).status_code == 404
    assert client.cookies.get(main.SESSION_COOKIE) == token
    assert client.get("/api/v1/auth/me").json() == {"username": "member", "is_admin": False}
    assert db.execute("SELECT count(*) AS n FROM sessions").fetchone()["n"] == 1


def test_session_lifecycle_and_expiration(api):
    client, db = api
    assert client.get("/api/v1/auth/me").status_code == 401
    assert login(client, password="incorrect").status_code == 401
    assert login(client, username="unknown").status_code == 401
    response = login(client)
    assert response.json() == {"username": "admin", "is_admin": True}
    cookie = response.headers["set-cookie"].lower()
    assert "httponly" in cookie and "secure" in cookie and "samesite=strict" in cookie
    assert client.get("/api/v1/auth/me").json() == {"username": "admin", "is_admin": True}
    token = client.cookies.get("peluang_session")
    stored = db.execute("SELECT token_hash FROM sessions").fetchone()["token_hash"]
    assert bytes(stored) == hashlib.sha256(token.encode()).digest()
    db.execute("UPDATE sessions SET expires_at = now() - interval '1 second'")
    assert client.get("/api/v1/auth/me").status_code == 401
    assert login(client).status_code == 200
    assert client.post("/api/v1/auth/logout", headers=HEADERS).status_code == 204
    assert client.get("/api/v1/auth/me").status_code == 401


def test_login_limit_precedes_verification_and_expires(api, monkeypatch):
    client, db = api
    monkeypatch.delenv("VERCEL", raising=False)
    with monkeypatch.context() as patch:
        patch.setattr(main, "_verified_account", lambda *_: None)
        for i in range(10):
            client.headers["X-Vercel-Forwarded-For"] = f"192.0.2.{i}"
            assert login(client, username=f"user{i}").status_code == 401
    denied = login(client)
    assert denied.status_code == 429 and 0 < int(denied.headers["Retry-After"]) <= 60
    assert db.execute("SELECT 1 FROM sessions").fetchone() is None
    monkeypatch.setenv("VERCEL", "1")
    assert login(client).status_code == 200
    db.execute("UPDATE login_limits SET expires_at = now() - interval '1 second'")
    monkeypatch.delenv("VERCEL")
    assert login(client).status_code == 200
    assert db.execute("SELECT attempts FROM login_limits").fetchall() == [{"attempts": 1}]


def test_invalid_login_does_not_reflect_password(api):
    client, _ = api
    password = "secret-marker" * 90
    response = login(client, password=password)
    assert response.status_code == 422
    assert "secret-marker" not in response.text


def test_csrf_applies_to_login_and_authenticated_mutations(api):
    client, _ = api
    credentials = {"username": "admin", "password": TEST_PASSWORD}
    assert client.post("/api/v1/auth/login", json=credentials).status_code == 403
    assert client.post("/api/v1/auth/login", json=credentials, headers={**HEADERS, "Origin": "https://attacker.example"}).status_code == 403
    assert login(client).status_code == 200
    assert client.post("/api/v1/assets", json={"name": "Mixer", "unit": "unit"}).status_code == 403
    assert client.post("/api/v1/auth/logout", headers={"Origin": "https://testserver"}).status_code == 403
    assert client.get("/api/v1/auth/me").status_code == 200


def test_only_admin_can_create_users_without_elevating_or_replacing_them(api):
    client, _ = api
    account = {"username": "Tim.A_1-2", "password": "x" * 12}
    assert client.post(USERS_URL, json=account, headers=HEADERS).status_code == 401
    assert login(client, "member").status_code == 200
    assert client.post(USERS_URL, json=account, headers=HEADERS).status_code == 403
    assert login(client).status_code == 200
    assert client.post(USERS_URL, json=account, headers={"Origin": HEADERS["Origin"]}).status_code == 403
    assert client.post(USERS_URL, json={**account, "is_admin": True}, headers=HEADERS).status_code == 422
    created = client.post(USERS_URL, json=account, headers=HEADERS)
    assert created.status_code == 201
    assert created.json() == {"username": account["username"], "is_admin": False}
    duplicate = client.post(USERS_URL, json={**account, "password": NEW_PASSWORD}, headers=HEADERS)
    assert duplicate.status_code == 409
    assert NEW_PASSWORD not in duplicate.text
    assert login(client, **account).json() == created.json()
    assert client.post(USERS_URL, json=account, headers=HEADERS).status_code == 403


def test_new_account_rejects_invalid_credentials_without_echoing_password(api):
    client, _ = api
    assert login(client).status_code == 200
    for invalid in ({"username": "ab"}, {"username": "a" * 65}, {"username": "ábc"},
                    {"password": "x" * 11}, {"password": "x" * 1025}):
        account = {"username": "abc", "password": TEST_PASSWORD, **invalid}
        response = client.post(USERS_URL, json=account, headers=HEADERS)
        assert response.status_code == 422
        assert account["password"] not in response.text


def test_rejected_password_changes_preserve_session_and_credentials(api):
    client, _ = api
    change = {"current_password": TEST_PASSWORD, "new_password": NEW_PASSWORD}
    assert client.post(PASSWORD_URL, json=change, headers=HEADERS).status_code == 401
    assert login(client, "member").status_code == 200
    assert client.post(PASSWORD_URL, json=change).status_code == 403
    for fields, status in (({"current_password": "wrong password"}, 403),
                           ({"new_password": TEST_PASSWORD}, 422),
                           ({"new_password": "x" * 11}, 422),
                           ({"new_password": "x" * 1025}, 422),
                           ({"username": "admin"}, 422)):
        body = {**change, **fields}
        response = client.post(PASSWORD_URL, json=body, headers=HEADERS)
        assert response.status_code == status
        assert body["current_password"] not in response.text
        assert body["new_password"] not in response.text
    assert client.get("/api/v1/auth/me").status_code == 200
    assert login(client, "member").status_code == 200


def test_password_change_revokes_all_sessions_of_only_the_current_user(api):
    client, db = api
    assert login(client).status_code == 200
    with TestClient(app, base_url="https://testserver") as member:
        assert login(member, "member").status_code == 200
        assert login(member, "member").status_code == 200
        change = {"current_password": TEST_PASSWORD, "new_password": "x" * 1024}
        response = member.post(PASSWORD_URL, json=change, headers=HEADERS)
        assert response.status_code == 204 and not response.content
        assert "peluang_session" not in member.cookies
        assert db.execute("SELECT count(*) AS n FROM sessions").fetchone()["n"] == 1
        assert client.get("/api/v1/auth/me").json() == {"username": "admin", "is_admin": True}
        assert login(member, "member").status_code == 401
        assert login(member, "member", change["new_password"]).status_code == 200


def test_login_cannot_issue_session_if_password_changed_during_verification(api, monkeypatch):
    client, db = api
    assert login(client).status_code == 200
    verify = hasher.verify

    # Interleave the two requests deterministically on the connection-local tables.
    def verify_then_change(self, *args, **kwargs):
        valid = verify(*args, **kwargs)
        patch.undo()
        change = {"current_password": TEST_PASSWORD, "new_password": NEW_PASSWORD}
        assert client.post(PASSWORD_URL, json=change, headers=HEADERS).status_code == 204
        return valid

    with monkeypatch.context() as patch:
        patch.setattr(type(hasher), "verify", verify_then_change)
        response = login(client)
    assert response.status_code == 401
    assert "peluang_session" not in client.cookies
    assert db.execute("SELECT * FROM sessions").fetchone() is None


def test_assets_require_auth_and_admin_and_validate_input(api):
    client, db = api
    assert client.get("/api/v1/assets").status_code == 401
    assert login(client, "member").status_code == 200
    assert client.post("/api/v1/assets", json={"name": "Mixer", "unit": "unit"}, headers=HEADERS).status_code == 403
    assert client.get("/api/v1/assets").json() == []
    assert login(client).status_code == 200
    assert client.post("/api/v1/assets", json={"name": "   ", "unit": "unit"}, headers=HEADERS).status_code == 422
    assert client.post("/api/v1/assets", json={"name": "Mix\u0000er", "unit": "unit"}, headers=HEADERS).status_code == 422
    created = client.post("/api/v1/assets", json={"name": " Mixer ", "unit": " unit "}, headers=HEADERS)
    assert created.status_code == 201
    asset = created.json()
    assert asset["name"] == "Mixer" and asset["unit"] == "unit"
    assert client.post("/api/v1/assets", json={"name": "Mixer", "unit": "unit"}, headers=HEADERS).status_code == 409
    assert client.get("/api/v1/assets").json() == [asset]
    assert login(client, "member").status_code == 200
    assert client.get("/api/v1/assets").json() == []
    db.execute("INSERT INTO asset_access SELECT %s, id FROM users WHERE username='member'", (asset["id"],))
    assert client.get("/api/v1/assets").json() == [asset]
    db.execute("DELETE FROM asset_access WHERE asset_id=%s", (asset["id"],))
    assert client.get("/api/v1/assets").json() == []
