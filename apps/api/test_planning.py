"""Integration tests use connection-local PostgreSQL tables and functions."""
import hashlib
import os
import time
import uuid
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from threading import Barrier

import psycopg
import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient
from psycopg import sql
from psycopg.rows import dict_row

from agent_api import router as agent_router
from main import database
from overview import router as overview_router
from production import router as production_router
from recovery import router as recovery_router
from trust import router as trust_router
from planning import eligible_candidates, router
from profiles import router as profiles_router
from requests_api import router as requests_router

HEADERS = {"Origin": "https://testserver", "X-Requested-With": "XMLHttpRequest"}


def install_schema(db, *, temporary=True):
    root = Path(__file__).resolve().parents[2] / "db"
    for path in sorted(root.glob("[0-9][0-9][0-9]_*.sql")):
        migration = path.read_text()
        if temporary:
            migration = migration.replace("CREATE TABLE ", "CREATE TEMP TABLE ")
            migration = migration.replace("CREATE FUNCTION ", "CREATE FUNCTION pg_temp.")
            migration = migration.replace("EXECUTE FUNCTION invalidate_", "EXECUTE FUNCTION pg_temp.invalidate_")
        db.execute(migration)


@pytest.fixture
def api(monkeypatch):
    dsn = os.environ.get("TEST_DATABASE_URL")
    if not dsn:
        pytest.skip("TEST_DATABASE_URL must point to an isolated PostgreSQL database")
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    with psycopg.connect(dsn, row_factory=dict_row, autocommit=True) as db:
        install_schema(db)
        ids = {}
        for name in ("owner", "alice", "bob", "outsider"):
            ids[name] = db.execute("INSERT INTO users(username,password_hash) VALUES (%s,'unused') RETURNING id", (name,)).fetchone()["id"]
            db.execute("INSERT INTO sessions(token_hash,user_id,expires_at) VALUES (%s,%s,now()+interval '1 hour')", (hashlib.sha256(name.encode()).digest(), ids[name]))
        request_id = db.execute("""INSERT INTO requests(owner_id,category,region,specification,unit,quantity,budget_idr,starts_at,ends_at,deadline,splittable,status)
            VALUES (%s,'food','bandung','halal','box',100,1000,now()+interval '2 hours',now()+interval '3 hours',now()+interval '1 hour',true,'published') RETURNING id""", (ids["owner"],)).fetchone()["id"]
        app = FastAPI()
        app.include_router(router)
        app.include_router(requests_router)
        app.include_router(profiles_router)
        app.include_router(agent_router)
        app.include_router(overview_router)
        app.include_router(production_router)
        app.include_router(recovery_router)
        app.include_router(trust_router)

        def connection():
            with db.transaction():
                yield db

        app.dependency_overrides[database] = connection
        with TestClient(app, base_url="https://testserver") as client:
            yield client, db, ids, request_id


def session(client, username):
    client.cookies.set("peluang_session", username)


def offer(db, ids, request_id, username, capacity, rate, asset_id=None):
    if asset_id is None:
        asset_id = db.execute("INSERT INTO assets(name,unit) VALUES (%s,'box') RETURNING id", (f"asset-{username}-{capacity}",)).fetchone()["id"]
        slot_id = db.execute("""INSERT INTO slots(asset_id,starts_at,ends_at,capacity)
            VALUES (%s,now()+interval '1 hour',now()+interval '4 hours',%s) RETURNING id""", (asset_id, capacity)).fetchone()["id"]
    else:
        slot_id = db.execute("SELECT id FROM slots WHERE asset_id=%s", (asset_id,)).fetchone()["id"]
    db.execute("INSERT INTO asset_access(asset_id,user_id) VALUES (%s,%s)", (asset_id, ids[username]))
    db.execute("INSERT INTO profiles(asset_id,user_id,category,region,specification,rate_idr) VALUES (%s,%s,'FOOD','BANDUNG','HALAL',%s)", (asset_id, ids[username], rate))
    db.execute("INSERT INTO interests(request_id,user_id,slot_id) VALUES (%s,%s,%s)", (request_id, ids[username], slot_id))
    return asset_id, slot_id


def proposal(client, request_id):
    session(client, "owner")
    response = client.post(f"/api/v1/requests/{request_id}/proposals", headers=HEADERS)
    assert response.status_code == 201
    return response.json()


def approve(client, proposal_id, *users):
    for username in users:
        session(client, username)
        response = client.post(f"/api/v1/proposals/{proposal_id}/decision", json={"approved": True}, headers=HEADERS)
        assert response.status_code == 200


def test_rani_price_offer_preserves_portions_and_requires_fresh_approval(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET quantity=300, budget_idr=6900000, specification='Ayam bakar' WHERE id=%s", (rid,))
    offer(db, ids, rid, "alice", 100, 20000)
    offer(db, ids, rid, "bob", 80, 22000)
    _, slot = offer(db, ids, rid, "outsider", 150, 27000)
    db.execute("UPDATE profiles SET specification='Ayam bakar' WHERE user_id IN (%s,%s,%s)",
               (ids["alice"], ids["bob"], ids["outsider"]))
    old = proposal(client, rid)
    assert old["total_idr"] == 7000000 and old["over_budget_idr"] == 100000
    approve(client, old["id"], "owner", "alice", "bob", "outsider")
    url = f"/api/v1/proposals/{old['id']}/offers"
    bid = {"slot_id": slot, "rate_idr": 26000, "note": "Tetap ayam bakar."}
    response = client.post(url, json=bid, headers=HEADERS)
    assert response.status_code == 201
    own = response.json()
    assert "total_idr" not in own and "savings_idr" not in own
    assert own["allocations"][0]["quantity"] == 120 and own["decisions"] == []
    assert client.post(url, json=bid, headers=HEADERS).status_code == 409
    session(client, "bob")
    other = client.get(f"/api/v1/proposals/{own['id']}")
    assert other.json()["allocations"] == [old["allocations"][1]]
    assert "savings_idr" not in other.json()
    session(client, "owner")
    plan = client.get(f"/api/v1/proposals/{own['id']}").json()
    assert plan["total_idr"] == 6880000 and plan["savings_idr"] == 120000
    assert plan["budget_idr"] - plan["total_idr"] == 20000
    assert plan["specification"] == old["specification"] == "Ayam bakar" and plan["decisions"] == []
    assert not plan["can_confirm"] and plan["version"] == old["version"] + 1
    assert plan["allocations"][-1]["profile_rate_idr"] == 27000
    assert plan["allocations"][-1]["note"] == bid["note"]
    assert eligible_candidates(db, rid, "owner")[-1]["rate_idr"] == 27000
    headers = {**HEADERS, "Idempotency-Key": "rani"}
    assert client.post(f"/api/v1/proposals/{old['id']}/confirm", headers=headers).status_code == 409
    confirm = f"/api/v1/proposals/{plan['id']}/confirm"
    approve(client, plan["id"], "alice", "bob", "owner")
    assert client.post(confirm, headers=headers).status_code == 409
    approve(client, plan["id"], "outsider")
    session(client, "owner")
    assert client.post(confirm, headers=headers).status_code == 200
    assert db.execute("SELECT reserved FROM slots WHERE id=%s", (slot,)).fetchone()["reserved"] == 120
    session(client, "outsider")
    assert client.post(f"/api/v1/proposals/{plan['id']}/offers", json=bid, headers=HEADERS).status_code == 409


def test_price_offer_scope_validation_and_expiry(api):
    client, db, ids, rid = api
    _, slot = offer(db, ids, rid, "alice", 60, 15)
    offer(db, ids, rid, "bob", 40, 20)
    plan = proposal(client, rid)
    url = f"/api/v1/proposals/{plan['id']}/offers"
    bid = {"slot_id": slot, "rate_idr": 12}
    for username in ("owner", "bob", "outsider"):
        session(client, username)
        assert client.post(url, json=bid, headers=HEADERS).status_code == 403
    session(client, "alice")
    assert client.post(url, json=bid).status_code == 403
    for change in ({"quantity": 1}, {"note": "a" * 301}, {"rate_idr": True}, {"rate_idr": -1},
                   {"rate_idr": 15}, {"rate_idr": 16}, {"rate_idr": 1.5}, {"specification": "different"}):
        assert client.post(url, json={**bid, **change}, headers=HEADERS).status_code == 422
    db.execute("UPDATE proposals SET expires_at=now() WHERE id=%s", (plan["id"],))
    assert client.post(url, json=bid, headers=HEADERS).status_code == 409
    assert db.execute("SELECT count(*) AS n FROM proposals").fetchone()["n"] == 1


def test_multiple_discounts_do_not_reallocate_or_survive_recalculation(api):
    client, db, ids, rid = api
    _, first = offer(db, ids, rid, "alice", 60, 10)
    _, second = offer(db, ids, rid, "bob", 100, 12)
    plan = proposal(client, rid)
    for who, slot, price in [("alice", first, 9), ("bob", second, 8)]:
        session(client, who)
        plan = client.post(f"/api/v1/proposals/{plan['id']}/offers",
                           json={"slot_id": slot, "rate_idr": price}, headers=HEADERS).json()
    session(client, "owner")
    view = client.get(f"/api/v1/proposals/{plan['id']}").json()
    assert view["total_idr"] == 860 and view["savings_idr"] == 220
    assert [(a["quantity"], a["rate_idr"]) for a in view["allocations"]] == [(40, 8), (60, 9)]
    reset = proposal(client, rid)
    assert reset["total_idr"] == 1080 and not reset.get("savings_idr")
    session(client, "alice")
    updated = client.post(f"/api/v1/proposals/{reset['id']}/offers",
                          json={"slot_id": first, "rate_idr": 8}, headers=HEADERS).json()
    db.execute("UPDATE profiles SET rate_idr=8 WHERE user_id=%s", (ids["alice"],))
    assert client.get(f"/api/v1/proposals/{updated['id']}").json()["status"] == "invalid"


def test_shared_slot_deduplication_order_and_privacy(api):
    client, db, ids, request_id = api
    asset, slot = offer(db, ids, request_id, "alice", 60, 5)
    offer(db, ids, request_id, "bob", 60, 4, asset)
    offers = eligible_candidates(db, request_id, "owner")
    assert [(o["slot_id"], o["provider_id"], o["capacity"]) for o in offers] == [(slot, ids["bob"], 60)]
    plan = proposal(client, request_id)
    assert plan["shortage"] == 40 and plan["total_idr"] == 240
    assert not plan["can_confirm"]
    assert plan["allocations"] == [{"slot_id": slot, "provider_id": ids["bob"], "quantity": 60,
                                    "rate_idr": 4, "profile_rate_idr": None, "note": None}]
    session(client, "bob")
    provider = client.get(f"/api/v1/proposals/{plan['id']}").json()
    assert "total_idr" not in provider and "budget_idr" not in provider
    session(client, "alice")
    assert client.get(f"/api/v1/proposals/{plan['id']}").status_code == 403
    session(client, "owner")
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "short"}).status_code == 409


def test_withdrawal_replans_without_reusing_decisions_or_leaking_history(api):
    client, db, ids, request_id = api
    db.execute("UPDATE requests SET quantity=300, budget_idr=3000000 WHERE id=%s", (request_id,))
    _, a = offer(db, ids, request_id, "alice", 150, 10000)
    _, b = offer(db, ids, request_id, "bob", 200, 10000)
    _, c = offer(db, ids, request_id, "outsider", 100, 10000)
    _, d = offer(db, ids, request_id, "outsider", 80, 10000)
    first = proposal(client, request_id)
    assert [(o["slot_id"], o["quantity"]) for o in first["allocations"]] == [(a, 150), (b, 150)]
    approve(client, first["id"], "owner", "alice", "bob")
    session(client, "owner")
    assert client.get("/api/v1/proposals").json()[0]["can_confirm"]

    session(client, "bob")
    assert client.delete(f"/api/v1/requests/{request_id}/interests/{b}", headers=HEADERS).status_code == 200
    second = proposal(client, request_id)
    assert [(o["slot_id"], o["quantity"]) for o in second["allocations"]] == [(a, 150), (c, 100), (d, 50)]
    assert second["total_idr"] == 3000000
    assert not second["can_confirm"] and second["decisions"] == []
    session(client, "bob")
    assert client.post(f"/api/v1/proposals/{second['id']}/decision", headers=HEADERS, json={"approved": True}).status_code == 403
    history = client.get("/api/v1/proposals").json()
    assert [p["id"] for p in history] == [first["id"]]
    assert history[0]["status"] == "invalid"
    assert [d["user_id"] for d in history[0]["decisions"]] == [ids["bob"]]
    approve(client, second["id"], "owner", "outsider")
    session(client, "owner")
    confirm = f"/api/v1/proposals/{second['id']}/confirm"
    headers = {**HEADERS, "Idempotency-Key": "replan"}
    assert client.post(confirm, headers=headers).status_code == 409
    approve(client, second["id"], "alice")
    session(client, "owner")
    assert client.get("/api/v1/proposals").json()[0]["can_confirm"]
    session(client, "alice")
    assert client.delete(f"/api/v1/requests/{request_id}/interests/{a}", headers=HEADERS).status_code == 200
    third = proposal(client, request_id)
    assert third["shortage"] == 120 and not third["can_confirm"]
    assert client.post(confirm, headers=headers).status_code == 409
    assert client.post(f"/api/v1/proposals/{third['id']}/confirm", headers=headers).status_code == 409
    assert db.execute("SELECT sum(reserved) AS n FROM slots").fetchone()["n"] == 0


def test_request_revision_preserves_terms_and_requires_fresh_consent(api):
    client, db, ids, request_id = api
    db.execute("UPDATE requests SET quantity=300, budget_idr=2900000 WHERE id=%s", (request_id,))
    offer(db, ids, request_id, "alice", 300, 10000)
    old = proposal(client, request_id)
    assert old["over_budget_idr"] == 100000
    approve(client, old["id"], "alice", "owner")
    assert not client.get("/api/v1/proposals").json()[0]["can_confirm"]
    body = {k: old[k] for k in ("category", "region", "specification", "unit", "quantity",
                                "starts_at", "ends_at", "deadline", "splittable")}
    response = client.put(f"/api/v1/requests/{request_id}", headers=HEADERS, json={**body, "budget_idr": 3000000})
    assert response.status_code == 200
    plan = proposal(client, request_id)
    assert plan["version"] == 2 and plan["budget_idr"] == 3000000
    assert not plan["can_confirm"] and not plan["decisions"]
    history = client.get(f"/api/v1/proposals/{old['id']}").json()
    assert history["status"] == "invalid" and history["budget_idr"] == 2900000
    assert not history["can_confirm"] and len(history["decisions"]) == 2
    session(client, "outsider")
    assert client.post(f"/api/v1/proposals/{old['id']}/decision", headers=HEADERS, json={"approved": True}).status_code == 403


def test_later_shared_offer_does_not_replace_approved_terms(api):
    client, db, ids, request_id = api
    asset, _ = offer(db, ids, request_id, "alice", 100, 5)
    plan = proposal(client, request_id)
    approve(client, plan["id"], "alice", "owner")
    offer(db, ids, request_id, "bob", 100, 4, asset)
    assert client.get("/api/v1/proposals").json()[0]["can_confirm"]
    response = client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                           headers={**HEADERS, "Idempotency-Key": "no-repricing"})
    assert response.status_code == 200
    assert client.get("/api/v1/orders").json()[0]["tasks"][0]["provider_id"] == ids["alice"]
    session(client, "bob")
    assert client.get("/api/v1/orders").json() == []


def test_rejection_slot_change_and_expiry_invalidate_old_approvals(api):
    client, db, ids, request_id = api
    _, slot = offer(db, ids, request_id, "alice", 100, 5)
    plan = proposal(client, request_id)
    approve(client, plan["id"], "owner")
    session(client, "alice")
    assert client.post(f"/api/v1/proposals/{plan['id']}/decision", json={"approved": False}, headers=HEADERS).status_code == 200
    newer = proposal(client, request_id)
    assert newer["version"] == 2 and newer["decisions"] == []
    approve(client, newer["id"], "owner", "alice")
    db.execute("UPDATE slots SET capacity=101 WHERE id=%s", (slot,))
    session(client, "owner")
    assert client.post(f"/api/v1/proposals/{newer['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "changed"}).status_code == 409
    fresh = proposal(client, request_id)
    db.execute("UPDATE proposals SET expires_at=now()-interval '1 second' WHERE id=%s", (fresh["id"],))
    assert client.post(f"/api/v1/proposals/{fresh['id']}/decision", json={"approved": True}, headers=HEADERS).status_code == 409
    assert db.execute("SELECT count(*) AS n FROM orders").fetchone()["n"] == 0


@pytest.mark.parametrize("invalid", ["true", "false", "yes", 1, 0, None])
def test_decision_rejects_non_boolean_without_changing_proposal(api, invalid):
    client, db, ids, request_id = api
    offer(db, ids, request_id, "alice", 100, 5)
    plan = proposal(client, request_id)

    response = client.post(f"/api/v1/proposals/{plan['id']}/decision",
                           json={"approved": invalid}, headers=HEADERS)
    assert response.status_code == 422
    assert db.execute("SELECT count(*) AS n FROM proposal_decisions").fetchone()["n"] == 0
    assert db.execute("SELECT status FROM proposals WHERE id=%s", (plan["id"],)).fetchone()["status"] == "active"


def test_confirmation_idempotency_and_task_authorization(api):
    client, db, ids, request_id = api
    offer(db, ids, request_id, "alice", 60, 5)
    offer(db, ids, request_id, "bob", 50, 6)
    plan = proposal(client, request_id)
    approve(client, plan["id"], "owner", "alice")
    session(client, "owner")
    headers = {**HEADERS, "Idempotency-Key": "order-1"}
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers=headers).status_code == 409
    assert not client.get("/api/v1/proposals").json()[0]["can_confirm"]
    approve(client, plan["id"], "bob")
    provider = client.get("/api/v1/proposals").json()[0]
    assert not provider["is_owner"] and not provider["can_confirm"]
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers=headers).status_code == 403
    session(client, "owner")
    ready = client.get("/api/v1/proposals").json()[0]
    assert ready["is_owner"] and ready["can_confirm"]
    response = client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers=headers)
    assert response.status_code == 200
    order_id = response.json()["order_id"]
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers=headers).json()["order_id"] == order_id
    assert not client.get("/api/v1/proposals").json()[0]["can_confirm"]
    # Confirmed terms are independent of subsequent changes to the source row.
    db.execute("UPDATE requests SET specification='changed' WHERE id=%s", (request_id,))
    order = client.get(f"/api/v1/orders/{order_id}").json()
    assert order["is_owner"] and len(order["tasks"]) == 2
    assert order["proposal_id"] == plan["id"] and order["version"] == plan["version"]
    assert client.get("/api/v1/orders").json() == [order]
    task = next(t for t in order["tasks"] if t["provider_id"] == ids["alice"])
    session(client, "bob")
    assert client.post(f"/api/v1/tasks/{task['id']}/transition", json={"action": "submit"}, headers=HEADERS).status_code == 403
    provider_order = client.get("/api/v1/orders").json()[0]
    assert client.get(f"/api/v1/orders/{order_id}").json() == provider_order
    assert not provider_order["is_owner"]
    assert [t["provider_id"] for t in provider_order["tasks"]] == [ids["bob"]]
    for field in ("category", "region", "specification", "unit", "starts_at", "ends_at"):
        assert provider_order[field] == order[field] == plan[field]
    assert not {"total_idr", "budget_idr", "idempotency_key", "request_snapshot"} & provider_order.keys()
    session(client, "alice")
    assert client.post(f"/api/v1/tasks/{task['id']}/transition", json={"action": "submit"}, headers=HEADERS).status_code == 200
    session(client, "owner")
    assert client.post(f"/api/v1/tasks/{task['id']}/transition", json={"action": "revise"}, headers=HEADERS).status_code == 200
    assert client.post(f"/api/v1/tasks/{task['id']}/transition", json={"action": "accept"}, headers=HEADERS).status_code == 409
    session(client, "alice")
    assert client.get("/api/v1/orders").json()[0]["tasks"][0]["status"] == "revision"
    assert client.post(f"/api/v1/tasks/{task['id']}/transition", json={"action": "submit"}, headers=HEADERS).status_code == 200
    session(client, "owner")
    accepted = client.post(f"/api/v1/tasks/{task['id']}/transition", json={"action": "accept"}, headers=HEADERS)
    assert accepted.json()["status"] == "active"
    assert client.post(f"/api/v1/tasks/{task['id']}/incidents", headers=HEADERS,
                       json={"description": "late", "completed_quantity": 0, "resolution": "release"}).status_code == 409
    session(client, "outsider")
    assert client.get(f"/api/v1/orders/{order_id}").status_code == 403
    assert client.get("/api/v1/orders").json() == []


def test_failed_second_task_rolls_back_order_and_reservations(api):
    client, db, ids, request_id = api
    offer(db, ids, request_id, "alice", 60, 5)
    offer(db, ids, request_id, "bob", 50, 6)
    plan = proposal(client, request_id)
    approve(client, plan["id"], "owner", "alice", "bob")
    db.execute("""CREATE FUNCTION pg_temp.fail_second_task() RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN IF EXISTS (SELECT 1 FROM tasks WHERE order_id=NEW.order_id) THEN
          RAISE EXCEPTION 'synthetic test failure'; END IF; RETURN NEW; END $$;
        CREATE TRIGGER fail_second BEFORE INSERT ON tasks FOR EACH ROW EXECUTE FUNCTION pg_temp.fail_second_task()""")
    session(client, "owner")
    with pytest.raises(psycopg.errors.RaiseException):
        client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "failure"})
    assert db.execute("SELECT count(*) AS n FROM orders").fetchone()["n"] == 0
    assert db.execute("SELECT sum(reserved) AS n FROM slots").fetchone()["n"] == 0


def test_incident_requires_both_parties_and_releases_only_unfinished(api):
    client, db, ids, request_id = api
    offer(db, ids, request_id, "alice", 100, 5)
    plan = proposal(client, request_id)
    approve(client, plan["id"], "owner", "alice")
    session(client, "owner")
    order_id = client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "incident"}).json()["order_id"]
    task_id = client.get(f"/api/v1/orders/{order_id}").json()["tasks"][0]["id"]
    incident = client.post(f"/api/v1/tasks/{task_id}/incidents", json={"description": "Equipment broke", "completed_quantity": 40, "resolution": "Complete 40; release the rest"}, headers=HEADERS).json()
    iid = incident["id"]
    assert client.get("/api/v1/orders").json()[0]["tasks"][0]["has_open_incident"]
    assert client.post(f"/api/v1/tasks/{task_id}/transition", headers=HEADERS, json={"action": "submit"}).status_code == 403
    session(client, "alice")
    assert client.post(f"/api/v1/tasks/{task_id}/transition", headers=HEADERS, json={"action": "submit"}).status_code == 409
    session(client, "owner")
    def approvals():
        response = client.get(f"/api/v1/tasks/{task_id}/incidents")
        assert response.status_code == 200
        item = response.json()[0]
        return item["requester_approved"], item["provider_approved"]

    assert approvals() == (False, False)
    assert client.post(f"/api/v1/incidents/{iid}/approve", headers=HEADERS).status_code == 200
    assert approvals() == (True, False)
    assert client.post(f"/api/v1/incidents/{iid}/resolve", headers=HEADERS).status_code == 409
    session(client, "alice")
    assert approvals() == (True, False)
    assert client.post(f"/api/v1/incidents/{iid}/approve", headers=HEADERS).status_code == 200
    assert approvals() == (True, True)
    assert client.post(f"/api/v1/incidents/{iid}/resolve", headers=HEADERS).status_code == 403
    session(client, "outsider")
    assert client.get(f"/api/v1/tasks/{task_id}/incidents").status_code == 403
    session(client, "owner")
    resolved = client.post(f"/api/v1/incidents/{iid}/resolve", headers=HEADERS)
    assert resolved.status_code == 200
    task = resolved.json()["tasks"][0]
    assert (task["quantity"], task["released"], task["status"]) == (40, 60, "submitted")
    assert task["original_quantity"] == 100 and not task["has_open_incident"]
    assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == 40
    assert client.post(f"/api/v1/incidents/{iid}/resolve", headers=HEADERS).status_code == 409


@pytest.mark.parametrize("completed_quantity", [0, 40])
def test_incident_release_cannot_complete_order(api, completed_quantity):
    client, db, ids, request_id = api
    offer(db, ids, request_id, "alice", 100, 5)
    plan = proposal(client, request_id)
    approve(client, plan["id"], "owner", "alice")
    session(client, "owner")
    response = client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                           headers={**HEADERS, "Idempotency-Key": "incident-release"})
    assert response.status_code == 200
    order_id = response.json()["order_id"]
    task_id = client.get(f"/api/v1/orders/{order_id}").json()["tasks"][0]["id"]
    response = client.post(f"/api/v1/tasks/{task_id}/incidents",
                           json={"description": "Equipment broke", "completed_quantity": completed_quantity,
                                 "resolution": "Release unfinished work"}, headers=HEADERS)
    assert response.status_code == 201
    incident_id = response.json()["id"]
    assert client.post(f"/api/v1/incidents/{incident_id}/approve", headers=HEADERS).status_code == 200
    session(client, "alice")
    assert client.post(f"/api/v1/incidents/{incident_id}/approve", headers=HEADERS).status_code == 200
    session(client, "owner")
    resolved = client.post(f"/api/v1/incidents/{incident_id}/resolve", headers=HEADERS)
    assert resolved.status_code == 200
    assert resolved.json()["status"] == "active"
    assert resolved.json()["tasks"][0]["released"] == 100 - completed_quantity
    if completed_quantity:
        accepted = client.post(f"/api/v1/tasks/{task_id}/transition",
                               json={"action": "accept"}, headers=HEADERS)
        assert accepted.status_code == 200
        assert accepted.json()["tasks"][0]["status"] == "accepted"
        assert accepted.json()["status"] == "active"
    else:
        assert resolved.json()["tasks"][0]["status"] == "cancelled"
    assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == completed_quantity


def test_budget_and_access_revocation_block_confirmation(api):
    client, db, ids, request_id = api
    asset, _ = offer(db, ids, request_id, "alice", 100, 11)
    plan = proposal(client, request_id)
    assert plan["shortage"] == 0 and plan["total_idr"] == 1100
    approve(client, plan["id"], "owner", "alice")
    session(client, "owner")
    headers = {**HEADERS, "Idempotency-Key": "budget"}
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers=headers).status_code == 409
    db.execute("UPDATE requests SET budget_idr=1200 WHERE id=%s", (request_id,))
    newer = proposal(client, request_id)
    approve(client, newer["id"], "owner", "alice")
    db.execute("DELETE FROM asset_access WHERE asset_id=%s AND user_id=%s", (asset, ids["alice"]))
    session(client, "owner")
    assert client.post(f"/api/v1/proposals/{newer['id']}/confirm", headers=headers).status_code == 409
    assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == 0


def test_unsplittable_only_one_provider_and_completion(api):
    client, db, ids, request_id = api
    db.execute("UPDATE requests SET splittable=false WHERE id=%s", (request_id,))
    offer(db, ids, request_id, "alice", 70, 1)
    offer(db, ids, request_id, "bob", 100, 7)
    plan = proposal(client, request_id)
    assert plan["shortage"] == 0 and len(plan["allocations"]) == 1
    assert plan["allocations"][0]["provider_id"] == ids["bob"]
    approve(client, plan["id"], "owner", "bob")
    session(client, "owner")
    order_id = client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "single"}).json()["order_id"]
    task_id = client.get(f"/api/v1/orders/{order_id}").json()["tasks"][0]["id"]
    session(client, "bob")
    assert client.post(f"/api/v1/tasks/{task_id}/transition", json={"action": "submit"}, headers=HEADERS).status_code == 200
    session(client, "owner")
    finished = client.post(f"/api/v1/tasks/{task_id}/transition", json={"action": "accept"}, headers=HEADERS)
    assert finished.json()["status"] == "completed"


@pytest.fixture
def concurrent_api(monkeypatch):
    """A unique schema permits concurrent connections without touching app tables."""
    dsn = os.environ.get("TEST_DATABASE_URL")
    if not dsn:
        pytest.skip("TEST_DATABASE_URL must point to an isolated PostgreSQL database")
    monkeypatch.setenv("PUBLIC_ORIGIN", "https://testserver")
    schema = "planning_test_" + uuid.uuid4().hex
    setup = psycopg.connect(dsn, row_factory=dict_row, autocommit=True)
    setup.execute(sql.SQL("CREATE SCHEMA {}").format(sql.Identifier(schema)))
    setup.execute(sql.SQL("SET search_path TO {}").format(sql.Identifier(schema)))
    install_schema(setup, temporary=False)
    ids = {}
    for name in ("owner", "alice"):
        ids[name] = setup.execute(
            "INSERT INTO users(username,password_hash) VALUES (%s,'unused') RETURNING id", (name,)
        ).fetchone()["id"]
        setup.execute(
            "INSERT INTO sessions(token_hash,user_id,expires_at) VALUES (%s,%s,now()+interval '1 hour')",
            (hashlib.sha256(name.encode()).digest(), ids[name]),
        )
    asset = setup.execute("INSERT INTO assets(name,unit) VALUES ('shared','box') RETURNING id").fetchone()["id"]
    setup.execute("INSERT INTO asset_access(asset_id,user_id) VALUES (%s,%s)", (asset, ids["alice"]))
    setup.execute(
        "INSERT INTO profiles(asset_id,user_id,category,region,specification,rate_idr) VALUES (%s,%s,'food','bandung','halal',5)",
        (asset, ids["alice"]),
    )
    slot = setup.execute("""INSERT INTO slots(asset_id,starts_at,ends_at,capacity)
        VALUES (%s,now()+interval '1 hour',now()+interval '4 hours',100) RETURNING id""", (asset,)).fetchone()["id"]
    request_ids = []
    for _ in range(2):
        request_id = setup.execute("""INSERT INTO requests(owner_id,category,region,specification,unit,quantity,budget_idr,starts_at,ends_at,deadline,splittable,status)
            VALUES (%s,'food','bandung','halal','box',100,1000,now()+interval '2 hours',now()+interval '3 hours',now()+interval '1 hour',true,'published') RETURNING id""",
            (ids["owner"],)).fetchone()["id"]
        setup.execute("INSERT INTO interests(request_id,user_id,slot_id) VALUES (%s,%s,%s)", (request_id, ids["alice"], slot))
        request_ids.append(request_id)

    app = FastAPI()
    app.include_router(router)
    app.include_router(recovery_router)
    app.include_router(trust_router)
    app.include_router(requests_router)
    app.include_router(production_router)

    def connection():
        with psycopg.connect(dsn, row_factory=dict_row, application_name=schema) as db:
            db.execute(sql.SQL("SET search_path TO {}").format(sql.Identifier(schema)))
            yield db

    app.dependency_overrides[database] = connection
    try:
        yield app, setup, request_ids
    finally:
        setup.close()


def ready_proposals(app, request_ids):
    plans = []
    with TestClient(app, base_url="https://testserver") as client:
        for request_id in request_ids:
            plan = proposal(client, request_id)
            approve(client, plan["id"], "owner", "alice")
            plans.append(plan["id"])
    return plans


def simultaneous_confirmations(app, db, proposal_ids, keys):
    barrier = Barrier(len(proposal_ids))

    def confirm(item):
        proposal_id, key = item
        with TestClient(app, base_url="https://testserver") as client:
            session(client, "owner")
            barrier.wait(timeout=10)
            response = client.post(f"/api/v1/proposals/{proposal_id}/confirm",
                                   headers={**HEADERS, "Idempotency-Key": key})
            return response.status_code, response.json()

    schema = db.execute("SELECT current_schema() AS name").fetchone()["name"]
    with psycopg.connect(os.environ["TEST_DATABASE_URL"]) as blocker:
        blocker.execute(sql.SQL("SET search_path TO {}").format(sql.Identifier(schema)))
        blocker.execute("SELECT id FROM assets ORDER BY id FOR UPDATE").fetchall()
        with ThreadPoolExecutor(max_workers=len(proposal_ids)) as pool:
            futures = [pool.submit(confirm, pair) for pair in zip(proposal_ids, keys)]
            try:
                deadline = time.monotonic() + 10
                while time.monotonic() < deadline:
                    waiting = db.execute(
                        "SELECT count(*) AS n FROM pg_stat_activity WHERE application_name=%s AND wait_event_type='Lock'",
                        (schema,),
                    ).fetchone()["n"]
                    if waiting == len(proposal_ids):
                        break
                    time.sleep(0.01)
                else:
                    pytest.fail("Both confirmation transactions did not reach a lock wait")
            finally:
                blocker.rollback()
            return [future.result(timeout=10) for future in futures]


@pytest.mark.parametrize("expiring", ["proposal", "request"])
def test_confirmation_rechecks_expiry_after_waiting_for_user_lock(concurrent_api, expiring):
    app, db, request_ids = concurrent_api
    request_id = request_ids[0]
    if expiring == "request":
        db.execute("UPDATE requests SET deadline=clock_timestamp()+interval '5 seconds' WHERE id=%s", (request_id,))
    plan = ready_proposals(app, [request_id])[0]
    if expiring == "request":
        db.execute("UPDATE proposals SET expires_at=clock_timestamp()+interval '1 hour' WHERE id=%s", (plan,))
        expires = db.execute("SELECT deadline AS expiry FROM requests WHERE id=%s", (request_id,)).fetchone()["expiry"]
    else:
        expires = db.execute("UPDATE proposals SET expires_at=clock_timestamp()+interval '5 seconds' WHERE id=%s RETURNING expires_at AS expiry", (plan,)).fetchone()["expiry"]

    def confirm():
        with TestClient(app, base_url="https://testserver") as client:
            session(client, "owner")
            return client.post(f"/api/v1/proposals/{plan}/confirm",
                               headers={**HEADERS, "Idempotency-Key": "late"})

    schema = db.execute("SELECT current_schema() AS name").fetchone()["name"]
    with psycopg.connect(os.environ["TEST_DATABASE_URL"]) as blocker:
        blocker.execute(sql.SQL("SET search_path TO {}").format(sql.Identifier(schema)))
        blocker.execute("SELECT id FROM users WHERE username='owner' FOR UPDATE")
        with ThreadPoolExecutor(max_workers=1) as pool:
            future = pool.submit(confirm)
            try:
                deadline = time.monotonic() + 10
                while time.monotonic() < deadline:
                    waiting = db.execute("""
                        SELECT count(*) AS n FROM pg_stat_activity
                        WHERE application_name=%s AND wait_event_type='Lock'
                          AND %s = ANY(pg_blocking_pids(pid))
                    """, (schema, blocker.info.backend_pid)).fetchone()["n"]
                    if waiting:
                        break
                    time.sleep(0.01)
                else:
                    pytest.fail("Confirmation did not reach the user lock")
                remaining = db.execute("SELECT EXTRACT(EPOCH FROM %s - clock_timestamp()) AS seconds", (expires,)).fetchone()["seconds"]
                if remaining > 0:
                    time.sleep(float(remaining) + 0.05)
            finally:
                blocker.rollback()
            response = future.result(timeout=10)
    assert response.status_code == 409
    assert db.execute("SELECT count(*) AS n FROM orders").fetchone()["n"] == 0
    assert db.execute("SELECT count(*) AS n FROM reservations").fetchone()["n"] == 0
    assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == 0
    assert db.execute("SELECT status FROM proposals WHERE id=%s", (plan,)).fetchone()["status"] == "active"
    assert db.execute("SELECT status FROM requests WHERE id=%s", (request_id,)).fetchone()["status"] == "published"


def test_concurrent_requests_cannot_overbook_shared_slot(concurrent_api):
    app, db, request_ids = concurrent_api
    plans = ready_proposals(app, request_ids)
    results = simultaneous_confirmations(app, db, plans, ["first", "second"])
    assert sorted(status for status, _ in results) == [200, 409]
    assert db.execute("SELECT reserved,capacity FROM slots").fetchone() == {"reserved": 100, "capacity": 100}
    assert db.execute("SELECT count(*) AS n FROM orders").fetchone()["n"] == 1
    assert db.execute("SELECT sum(quantity) AS n FROM reservations").fetchone()["n"] == 100
    with TestClient(app, base_url="https://testserver") as client:
        session(client, "owner")
        history = client.get("/api/v1/proposals").json()
        assert sorted(p["status"] for p in history) == ["confirmed", "invalid"]
        assert all(not p["can_confirm"] for p in history)
        displaced = next(p for p in history if p["status"] == "invalid")
        task = client.get("/api/v1/orders").json()[0]["tasks"][0]
        incident = client.post(f"/api/v1/tasks/{task['id']}/incidents", headers=HEADERS,
                               json={"description": "Stopped", "completed_quantity": 0, "resolution": "Release"}).json()
        path = f"/api/v1/incidents/{incident['id']}"
        for actor in ("alice", "owner"):
            session(client, actor)
            assert client.post(f"{path}/approve", headers=HEADERS).status_code == 200
        assert client.post(f"{path}/resolve", headers=HEADERS).status_code == 200
        assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == 0
        assert client.get(f"/api/v1/proposals/{displaced['id']}").json()["status"] == "invalid"
        assert client.post(f"/api/v1/proposals/{displaced['id']}/confirm",
                           headers={**HEADERS, "Idempotency-Key": "released"}).status_code == 409


def test_remaining_capacity_keeps_compatible_plan_confirmable(concurrent_api):
    app, db, request_ids = concurrent_api
    db.execute("UPDATE requests SET quantity=50")
    one, two = ready_proposals(app, request_ids)
    with TestClient(app, base_url="https://testserver") as client:
        session(client, "owner")
        headers = {**HEADERS, "Idempotency-Key": "same-key"}
        assert client.post(f"/api/v1/proposals/{one}/confirm", headers=headers).status_code == 200
        assert client.get(f"/api/v1/proposals/{two}").json()["can_confirm"]
        assert client.post(f"/api/v1/proposals/{two}/confirm", headers=headers).status_code == 409
        assert client.post(f"/api/v1/proposals/{two}/confirm",
                           headers={**HEADERS, "Idempotency-Key": "different-key"}).status_code == 200
        assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == 100


@pytest.mark.parametrize(("unit", "expected"), [("sesi", [200, 200]), ("hari", [200, 409])])
def test_concurrent_bookings_across_distinct_slots_of_one_asset(concurrent_api, unit, expected):
    app, db, request_ids = concurrent_api
    db.execute("UPDATE assets SET unit=%s", (unit.upper(),))
    db.execute("UPDATE requests SET unit=%s, quantity=1", (unit,))
    db.execute("UPDATE slots SET capacity=1")
    later = db.execute("""INSERT INTO slots(asset_id,starts_at,ends_at,capacity)
        SELECT asset_id, ends_at, ends_at+interval '3 hours', 1 FROM slots RETURNING id""").fetchone()["id"]
    db.execute("""UPDATE requests SET starts_at=starts_at+interval '3 hours', ends_at=ends_at+interval '3 hours'
                  WHERE id=%s""", (request_ids[1],))
    db.execute("UPDATE interests SET slot_id=%s WHERE request_id=%s", (later, request_ids[1]))
    plans = ready_proposals(app, request_ids)
    results = simultaneous_confirmations(app, db, plans, ["first", "second"])
    assert sorted(status for status, _ in results) == expected
    assert db.execute("SELECT sum(reserved) AS n FROM slots").fetchone()["n"] == expected.count(200)
    if unit == "hari":
        loser = next(i for i, (status, _) in enumerate(results) if status == 409)
        assert eligible_candidates(db, request_ids[loser], "owner") == []
        assert db.execute("SELECT status FROM proposals WHERE id=%s", (plans[loser],)).fetchone()["status"] == "invalid"


def test_session_cannot_stitch_intervals_and_counts_remaining_places(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET unit='SESI', quantity=3")
    _, whole = offer(db, ids, rid, "alice", 4, 10)
    _, partial = offer(db, ids, rid, "bob", 3, 5)
    db.execute("UPDATE assets SET unit='sesi'")
    db.execute("UPDATE slots SET reserved=2 WHERE id=%s", (whole,))
    db.execute("UPDATE slots SET ends_at=(SELECT starts_at+interval '30 minutes' FROM requests) WHERE id=%s", (partial,))
    second = db.execute("""INSERT INTO slots(asset_id,starts_at,ends_at,capacity)
        SELECT asset_id,ends_at,ends_at+interval '30 minutes',3 FROM slots WHERE id=%s RETURNING id""",
        (partial,)).fetchone()["id"]
    db.execute("INSERT INTO interests(request_id,user_id,slot_id) VALUES (%s,%s,%s)", (rid, ids["bob"], second))
    session(client, "bob")
    assert client.get("/api/v1/opportunities").json()["items"] == []
    assert [(c["slot_id"], c["capacity"]) for c in eligible_candidates(db, rid, "owner")] == [(whole, 2)]
    assert proposal(client, rid)["shortage"] == 1
    db.execute("UPDATE slots SET ends_at=(SELECT ends_at FROM requests) WHERE id=%s", (partial,))
    db.execute("UPDATE slots SET starts_at=(SELECT ends_at FROM requests), ends_at=ends_at+interval '1 hour' WHERE id=%s",
               (second,))
    db.execute("UPDATE slots SET capacity=1 WHERE id=%s", (partial,))
    plan = proposal(client, rid)
    assert [(a["slot_id"], a["quantity"]) for a in plan["allocations"]] == [(partial, 1), (whole, 2)]
    approve(client, plan["id"], "alice", "bob", "owner")
    response = client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "session"})
    assert response.status_code == 200
    session(client, "alice")
    task = client.get("/api/v1/orders").json()[0]["tasks"][0]
    assert client.post(f"/api/v1/tasks/{task['id']}/return", headers=HEADERS).status_code == 409
    assert db.execute("SELECT reserved FROM slots WHERE id=%s", (whole,)).fetchone()["reserved"] == 4


def test_rental_return_requires_assigned_provider_and_fresh_consent(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET unit='HaRi', quantity=2")
    _, first = offer(db, ids, rid, "alice", 1, 5)
    offer(db, ids, rid, "bob", 1, 6)
    db.execute("UPDATE assets SET unit='hari'")
    later = db.execute("""INSERT INTO slots(asset_id,starts_at,ends_at,capacity)
        SELECT asset_id, ends_at, ends_at+interval '3 hours', 1 FROM slots WHERE id=%s RETURNING id""",
        (first,)).fetchone()["id"]
    next_id = db.execute("""INSERT INTO requests(owner_id,category,region,specification,unit,quantity,
        budget_idr,starts_at,ends_at,deadline,splittable,status)
        SELECT owner_id,category,region,specification,unit,1,budget_idr,starts_at+interval '3 hours',
               ends_at+interval '3 hours',deadline,splittable,status FROM requests WHERE id=%s RETURNING id""",
        (rid,)).fetchone()["id"]
    session(client, "alice")
    interest = f"/api/v1/requests/{next_id}/interests/{later}"
    assert client.post(interest, headers=HEADERS).status_code == 201
    displaced = proposal(client, next_id)
    approve(client, displaced["id"], "alice", "owner")
    plan = proposal(client, rid)
    assert [a["quantity"] for a in plan["allocations"]] == [1, 1]
    approve(client, plan["id"], "alice", "bob", "owner")
    headers = {**HEADERS, "Idempotency-Key": "rental"}
    oid = client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers=headers).json()["order_id"]
    order = client.get(f"/api/v1/orders/{oid}").json()
    task = next(t for t in order["tasks"] if t["provider_id"] == ids["alice"])
    assert task["returned_at"] is None
    path = f"/api/v1/tasks/{task['id']}"
    for username in ("owner", "outsider", "bob"):
        session(client, username)
        assert client.post(path + "/return", headers=HEADERS).status_code == 403
    session(client, "alice")
    assert client.post(path + "/return").status_code == 403
    assert client.post(path + "/return", headers=HEADERS).status_code == 409
    assert client.post(path + "/transition", headers=HEADERS, json={"action": "submit"}).status_code == 200
    session(client, "owner")
    assert client.post(path + "/transition", headers=HEADERS, json={"action": "accept"}).status_code == 200
    # Simulate an overdue rental while the next request is still open.
    db.execute("""UPDATE proposals SET request_snapshot=request_snapshot || jsonb_build_object(
        'starts_at', now()-interval '2 hours', 'ends_at', now()-interval '1 hour') WHERE id=%s""", (plan["id"],))
    assert eligible_candidates(db, next_id, "owner") == []
    session(client, "alice")
    assert client.get("/api/v1/opportunities").json()["items"] == []
    assert client.post(interest, headers=HEADERS).status_code == 409
    returned = client.post(path + "/return", headers=HEADERS)
    assert returned.status_code == 200
    own = returned.json()["tasks"]
    assert len(own) == 1 and own[0]["returned_at"] and own[0]["released"] == 0
    assert client.post(path + "/return", headers=HEADERS).json()["tasks"] == own
    assert client.get("/api/v1/orders").json()[0]["tasks"] == own
    assert client.get("/api/v1/opportunities").json()["items"][0]["slot_id"] == later
    assert db.execute("SELECT reserved FROM slots WHERE id=%s", (first,)).fetchone()["reserved"] == 0
    assert eligible_candidates(db, next_id, "owner")[0]["slot_id"] == later
    session(client, "owner")
    old = f"/api/v1/proposals/{displaced['id']}"
    assert client.get(old).json()["status"] == "invalid"
    assert client.post(old + "/confirm", headers={**HEADERS, "Idempotency-Key": "stale"}).status_code == 409
    fresh = proposal(client, next_id)
    assert not fresh["decisions"] and fresh["shortage"] == 0


def test_legacy_rental_offers_must_be_repaired_before_matching(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET unit='hari', quantity=2")
    asset, slot = offer(db, ids, rid, "alice", 2, 10)
    db.execute("UPDATE assets SET unit='hari'")
    session(client, "alice")
    assert client.get("/api/v1/opportunities").json()["items"] == []
    assert eligible_candidates(db, rid, "owner") == []
    current = client.get(f"/api/v1/slots?asset_id={asset}").json()[0]
    data = {"capacity": 1, "starts_at": current["starts_at"], "ends_at": current["ends_at"]}
    assert client.patch(f"/api/v1/slots/{slot}", headers=HEADERS, json=data).status_code == 200
    assert proposal(client, rid)["shortage"] == 1
    db.execute("UPDATE requests SET ends_at=starts_at+interval '25 hours'")
    db.execute("UPDATE slots SET ends_at=starts_at+interval '48 hours'")
    assert eligible_candidates(db, rid, "owner") == []


def test_cancelled_rental_stays_blocked_until_provider_records_return(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET unit='hari', quantity=1")
    asset, slot = offer(db, ids, rid, "alice", 1, 10)
    db.execute("UPDATE assets SET unit='hari'")
    plan = proposal(client, rid)
    approve(client, plan["id"], "alice", "owner")
    response = client.post(f"/api/v1/proposals/{plan['id']}/confirm", headers={**HEADERS, "Idempotency-Key": "cancel"})
    assert response.status_code == 200
    task = client.get("/api/v1/orders").json()[0]["tasks"][0]
    path = f"/api/v1/tasks/{task['id']}"
    incident = client.post(path + "/incidents", headers=HEADERS,
                           json={"description": "Tidak jadi", "completed_quantity": 0, "resolution": "Batalkan"}).json()
    case = f"/api/v1/incidents/{incident['id']}"
    for actor in ("alice", "owner"):
        session(client, actor)
        assert client.post(case + "/approve", headers=HEADERS).status_code == 200
    resolved = client.post(case + "/resolve", headers=HEADERS).json()["tasks"][0]
    assert resolved["status"] == "cancelled" and resolved["released"] == 1 and not resolved["returned_at"]
    session(client, "alice")
    changes = {"starts_at": "2030-01-01T03:00:00Z", "ends_at": "2030-01-01T04:00:00Z", "capacity": 1}
    assert client.patch(f"/api/v1/slots/{slot}", headers=HEADERS, json=changes).status_code == 409
    assert client.get(f"/api/v1/slots?asset_id={asset}").json()[0]["reserved"] == 0
    # A new request with exactly the cancelled slot's terms still cannot use it.
    data = {k: plan[k] for k in ("category", "region", "specification", "unit", "quantity", "budget_idr",
                                "starts_at", "ends_at", "deadline", "splittable")}
    session(client, "owner")
    another = client.post("/api/v1/requests", headers=HEADERS, json=data).json()["id"]
    assert client.post(f"/api/v1/requests/{another}/publish", headers=HEADERS).status_code == 200
    session(client, "alice")
    assert client.get("/api/v1/opportunities").json()["items"] == []
    returned = client.post(path + "/return", headers=HEADERS)
    assert returned.status_code == 200 and returned.json()["tasks"][0]["returned_at"]
    assert client.get("/api/v1/opportunities").json()["items"][0]["id"] == another


def test_return_and_incident_do_not_release_the_same_capacity_twice(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET unit='hari', quantity=1")
    _, slot = offer(db, ids, rid, "alice", 1, 10)
    db.execute("UPDATE assets SET unit='hari'")
    plan = proposal(client, rid)
    approve(client, plan["id"], "alice", "owner")
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                       headers={**HEADERS, "Idempotency-Key": "held"}).status_code == 200
    db.execute("""UPDATE proposals SET request_snapshot=request_snapshot || jsonb_build_object(
        'starts_at', now()-interval '1 hour') WHERE id=%s""", (plan["id"],))
    session(client, "alice")
    task = client.get("/api/v1/orders").json()[0]["tasks"][0]
    path = f"/api/v1/tasks/{task['id']}"
    data = {"description": "Terlambat", "completed_quantity": 1, "resolution": "Terima"}
    iid = client.post(path + "/incidents", headers=HEADERS, json=data).json()["id"]
    assert client.post(path + "/return", headers=HEADERS).status_code == 409
    for actor in ("alice", "owner"):
        session(client, actor)
        assert client.post(f"/api/v1/incidents/{iid}/approve", headers=HEADERS).status_code == 200
    assert client.post(f"/api/v1/incidents/{iid}/resolve", headers=HEADERS).status_code == 200
    session(client, "alice")
    recorded = client.post(path + "/return", headers=HEADERS).json()["tasks"][0]
    assert recorded["returned_at"] and recorded["status"] == "submitted"
    db.execute("UPDATE slots SET reserved=1 WHERE id=%s", (slot,))
    assert client.post(path + "/return", headers=HEADERS).json()["tasks"][0] == recorded
    assert client.post(path + "/incidents", headers=HEADERS, json={**data, "completed_quantity": 0}).status_code == 409
    assert db.execute("SELECT reserved FROM slots WHERE id=%s", (slot,)).fetchone()["reserved"] == 1


def test_concurrent_idempotency_returns_same_order(concurrent_api):
    app, db, request_ids = concurrent_api
    plan = ready_proposals(app, request_ids[:1])[0]
    results = simultaneous_confirmations(app, db, [plan, plan], ["same-key", "same-key"])
    assert [status for status, _ in results] == [200, 200]
    assert results[0][1]["order_id"] == results[1][1]["order_id"]
    assert db.execute("SELECT count(*) AS n FROM orders").fetchone()["n"] == 1
    assert db.execute("SELECT reserved FROM slots").fetchone()["reserved"] == 100
