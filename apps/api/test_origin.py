import pytest
from fastapi.testclient import TestClient

from main import app, public_origin


@pytest.mark.parametrize("origin", ["http://example.com", "https://user@example.com", "https://example.com/path", "https://example.com/", "null", ""])
def test_origin_configuration_rejects_unsafe_values(monkeypatch, origin):
    monkeypatch.setenv("PUBLIC_ORIGIN", origin)
    with pytest.raises(RuntimeError):
        public_origin()


@pytest.mark.parametrize("origin", ["https://example.com", "http://localhost:3000", "http://127.0.0.1:3000", "http://[::1]:3000"])
def test_origin_configuration_accepts_secure_or_loopback_values(monkeypatch, origin):
    monkeypatch.setenv("PUBLIC_ORIGIN", origin)
    assert public_origin() == origin


def test_readiness_does_not_pass_or_expose_configuration_without_database(monkeypatch):
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    monkeypatch.delenv("DATABASE_URL", raising=False)
    with TestClient(app) as client:
        response = client.get("/api/v1/ready")
        assert response.status_code == 503
        assert response.json() == {"detail": "Service not ready"}


def test_unavailable_database_does_not_expose_server_details(monkeypatch):
    monkeypatch.delenv("DATABASE_URL", raising=False)
    with TestClient(app) as client:
        response = client.get("/api/v1/auth/me")
        assert response.status_code == 503
        assert response.json() == {"detail": "Service not ready"}


def test_login_rejects_cross_origin_and_missing_custom_header_without_database(monkeypatch):
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    with TestClient(app, base_url="https://testserver") as client:
        body = {"username": "someone", "password": "not relevant"}
        assert client.post("/api/v1/auth/login", json=body, headers={"Origin": "https://evil.example", "X-Requested-With": "XMLHttpRequest"}).status_code == 403
        assert client.post("/api/v1/auth/login", json=body, headers={"Origin": "https://testserver"}).status_code == 403
