"""FR-022: business identity, admin decisions and one review per accepted task."""
import hashlib
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier

from fastapi.testclient import TestClient

from test_planning import HEADERS, api, approve, concurrent_api, offer, proposal, session


BUSINESSES = "/api/v1/businesses"
ME = BUSINESSES + "/me"
IDENTITY = {"name": "Dapur Kenari", "portfolio": "Nasi kotak untuk rapat.", "version": 0}


def confirm_tasks(client, rid, *providers):
    plan = proposal(client, rid)
    approve(client, plan["id"], *providers, "owner")
    response = client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                           headers={**HEADERS, "Idempotency-Key": "trust"})
    assert response.status_code == 200
    return client.get(f"/api/v1/orders/{response.json()['order_id']}").json()["tasks"]


def transition(client, task_id, actor, action):
    session(client, actor)
    response = client.post(f"/api/v1/tasks/{task_id}/transition", headers=HEADERS, json={"action": action})
    assert response.status_code == 200


def test_verification_requires_current_identity_and_independent_admin(api):
    client, db, ids, rid = api
    offer(db, ids, rid, "alice", 100, 4)
    path = f"{BUSINESSES}/{ids['alice']}"
    check = f"/api/v1/admin/businesses/{ids['alice']}/verification"
    assert client.get(BUSINESSES).status_code == 401
    session(client, "owner")
    assert client.put(ME, headers=HEADERS, json=IDENTITY).status_code == 403
    assert client.get(path).status_code == 404
    session(client, "alice")
    assert client.put(ME, json=IDENTITY).status_code == 403
    for change in ({"verified": True}, {"provider_id": ids["bob"]}, {"name": " "},
                   {"name": "a" * 121}, {"portfolio": "a" * 2001}, {"portfolio": "a\0b"}):
        assert client.put(ME, headers=HEADERS, json={**IDENTITY, **change}).status_code == 422
    assert client.get(BUSINESSES).json() == []
    saved = client.put(ME, headers=HEADERS, json=IDENTITY).json()
    assert saved["name"] == IDENTITY["name"] and saved["portfolio"] == IDENTITY["portfolio"]
    assert not saved["verified"] and saved["checked_at"] is None
    assert saved["review_count"] == 0 and saved["average_rating"] is None
    assert saved["timed_count"] == saved["accepted_count"] == saved["cancelled_count"] == 0
    assert client.put(ME, headers=HEADERS, json={**IDENTITY, "name": "Stale"}).status_code == 409
    decision = {"verified": True, "version": saved["version"]}
    assert client.put(check, headers=HEADERS, json=decision).status_code == 403
    db.execute("UPDATE users SET is_admin=true WHERE username IN ('alice','bob')")
    assert client.put(check, headers=HEADERS, json=decision).status_code == 403
    session(client, "bob")
    assert client.put(check, json=decision).status_code == 403
    assert client.put(check, headers=HEADERS, json={**decision, "verified": "true"}).status_code == 422
    verified = client.put(check, headers=HEADERS, json=decision).json()
    assert verified["verified"] and verified["checked_at"]
    assert db.execute("SELECT checked_by FROM businesses").fetchone()["checked_by"] == ids["bob"]
    session(client, "owner")
    assert client.get(BUSINESSES).json() == [
        {"provider_id": ids["alice"], "name": IDENTITY["name"], "verified": True}]
    public = client.get(path).json()
    assert public["verified"] and public["review_count"] == 0
    assert not {"username", "checked_by", "rate_idr", "asset_id", "specification"} & public.keys()
    session(client, "bob")
    revoked = client.put(check, headers=HEADERS, json={"verified": False, "version": verified["version"]}).json()
    assert not revoked["verified"] and revoked["checked_at"]
    verified = client.put(check, headers=HEADERS, json={"verified": True, "version": revoked["version"]}).json()
    session(client, "alice")
    changed = client.put(ME, headers=HEADERS, json={**IDENTITY, "version": verified["version"],
                                                    "name": "Usaha lain"}).json()
    assert not changed["verified"] and changed["checked_at"] is None
    session(client, "bob")
    assert client.put(check, headers=HEADERS, json=decision).status_code == 409
    assert not client.get(path).json()["verified"]
    db.execute("DELETE FROM asset_access WHERE user_id=%s", (ids["alice"],))
    assert client.get(BUSINESSES).json() == [] and client.get(path).status_code == 404
    assert client.put(check, headers=HEADERS, json={**decision, "version": changed["version"]}).status_code == 403


def test_demo_sessions_cannot_record_verification(api, monkeypatch):
    client, db, ids, rid = api
    offer(db, ids, rid, "alice", 100, 4)
    session(client, "alice")
    card = client.put(ME, headers=HEADERS, json=IDENTITY).json()
    monkeypatch.setenv("PELUANG_DEMO", "1")
    token = "demo.test-trust"
    db.execute("UPDATE users SET username='panitia', password_hash='!' WHERE id=%s", (ids["owner"],))
    db.execute("UPDATE sessions SET token_hash=%s WHERE user_id=%s",
               (hashlib.sha256(token.encode()).digest(), ids["owner"]))
    session(client, token)
    url = f"/api/v1/admin/businesses/{ids['alice']}/verification"
    payload = {"verified": True, "version": card["version"]}
    assert client.put(url, headers=HEADERS, json=payload).status_code == 403
    db.execute("UPDATE users SET is_admin=true WHERE id=%s", (ids["owner"],))
    assert client.put(url, headers=HEADERS, json=payload).status_code == 401
    assert db.execute("SELECT checked_at FROM businesses").fetchone()["checked_at"] is None


def test_rental_feedback_is_excluded_from_business_history(api):
    client, db, ids, rid = api
    db.execute("UPDATE requests SET quantity=1,unit='hari' WHERE id=%s", (rid,))
    asset, _ = offer(db, ids, rid, "alice", 1, 4)
    db.execute("UPDATE assets SET unit='hari' WHERE id=%s", (asset,))
    task_id = confirm_tasks(client, rid, "alice")[0]["id"]
    transition(client, task_id, "alice", "submit")
    transition(client, task_id, "owner", "accept")
    assert client.post(f"/api/v1/tasks/{task_id}/review", headers=HEADERS, json={"rating": 4}).status_code == 409
    assert client.get(f"{BUSINESSES}/{ids['alice']}").json()["accepted_count"] == 0


def test_reviews_are_transaction_bound_and_comments_are_not_public(api):
    client, db, ids, rid = api
    offer(db, ids, rid, "alice", 60, 4)
    offer(db, ids, rid, "bob", 40, 5)
    session(client, "alice")
    client.put(ME, headers=HEADERS, json=IDENTITY)
    tasks = confirm_tasks(client, rid, "alice", "bob")
    task_id = next(t["id"] for t in tasks if t["provider_id"] == ids["alice"])
    path = f"/api/v1/tasks/{task_id}/review"
    review = {"rating": 5, "comment": "Catatan khusus untuk penyedia"}
    assert client.post(path, headers=HEADERS, json=review).status_code == 409
    transition(client, task_id, "alice", "submit")
    session(client, "owner")
    assert client.post(path, headers=HEADERS, json=review).status_code == 409
    transition(client, task_id, "owner", "accept")
    for actor in ("alice", "bob", "outsider"):
        session(client, actor)
        assert client.post(path, headers=HEADERS, json=review).status_code == 403
    session(client, "owner")
    assert client.post(path, json=review).status_code == 403
    for change in ({"rating": True}, {"rating": 0}, {"rating": 6}, {"rating": 2.5}, {"comment": "\0"},
                   {"comment": "a" * 601}, {"reviewer_id": ids["bob"]}):
        assert client.post(path, headers=HEADERS, json={**review, **change}).status_code == 422
    assert db.execute("SELECT count(*) AS n FROM task_reviews").fetchone()["n"] == 0
    response = client.post(path, headers=HEADERS, json=review)
    assert response.status_code == 201 and response.json() == review
    assert client.post(path, headers=HEADERS, json={"rating": 1}).status_code == 409
    session(client, "alice")
    assert client.get("/api/v1/orders").json()[0]["tasks"][0]["review"] == review
    session(client, "bob")
    assert review["comment"] not in client.get("/api/v1/orders").text
    session(client, "outsider")
    public = client.get(f"{BUSINESSES}/{ids['alice']}")
    assert review["comment"] not in public.text and "reviewer_id" not in public.text
    stats = public.json()
    assert not stats["verified"] and stats["review_count"] == 1 and stats["average_rating"] == 5
    assert stats["accepted_count"] == stats["on_time_count"] == stats["timed_count"] == 1
    assert stats["cancelled_count"] == 0


def test_legacy_missing_times_cancellations_and_actual_submission_against_snapshot(api):
    client, db, ids, rid = api
    for capacity in (10, 20, 30, 40):
        offer(db, ids, rid, "alice", capacity, 5)
    tasks = confirm_tasks(client, rid, "alice")
    late, unknown, cancelled, punctual = [t["id"] for t in tasks]
    for task_id in (late, unknown, punctual):
        transition(client, task_id, "alice", "submit")
        transition(client, task_id, "owner", "accept")
    # The buyer accepted much later. Use only the actual submission and agreed end time.
    db.execute("""UPDATE tasks SET submitted_at=(SELECT ends_at FROM requests) + interval '1 second',
                  accepted_at=(SELECT ends_at FROM requests) + interval '1 day' WHERE id=%s""", (late,))
    db.execute("UPDATE tasks SET submitted_at=NULL, accepted_at=NULL WHERE id=%s", (unknown,))
    db.execute("""UPDATE tasks SET submitted_at=(SELECT ends_at FROM requests),
                  accepted_at=(SELECT ends_at FROM requests) + interval '1 day' WHERE id=%s""", (punctual,))
    db.execute("UPDATE tasks SET status='cancelled' WHERE id=%s", (cancelled,))
    db.execute("UPDATE requests SET ends_at=ends_at+interval '2 days' WHERE id=%s", (rid,))
    assert client.post(f"/api/v1/tasks/{cancelled}/review", headers=HEADERS, json={"rating": 5}).status_code == 409
    for task_id, rating in ((unknown, 1), (punctual, 4)):
        assert client.post(f"/api/v1/tasks/{task_id}/review", headers=HEADERS, json={"rating": rating}).status_code == 201
    stats = client.get(f"{BUSINESSES}/{ids['alice']}").json()
    assert stats["name"] is None and not stats["verified"]
    assert stats["accepted_count"] == 3 and stats["cancelled_count"] == 1
    assert stats["timed_count"] == 2 and stats["on_time_count"] == 1
    assert stats["review_count"] == 2 and stats["average_rating"] == 2.5
    session(client, "outsider")
    assert client.get(f"{BUSINESSES}/{ids['alice']}").status_code == 404


def test_two_sessions_cannot_review_the_same_task_twice(concurrent_api):
    app, db, request_ids = concurrent_api
    with TestClient(app, base_url="https://testserver") as client:
        task_id = confirm_tasks(client, request_ids[0], "alice")[0]["id"]
        transition(client, task_id, "alice", "submit")
        transition(client, task_id, "owner", "accept")
    barrier = Barrier(2)

    def review(rating):
        with TestClient(app, base_url="https://testserver") as client:
            session(client, "owner")
            barrier.wait(timeout=10)
            response = client.post(f"/api/v1/tasks/{task_id}/review", headers=HEADERS, json={"rating": rating})
            return response.status_code, rating

    with ThreadPoolExecutor(max_workers=2) as pool:
        results = sorted(pool.map(review, [1, 5]))
    assert [status for status, _ in results] == [201, 409]
    assert db.execute("SELECT task_id, rating FROM task_reviews").fetchall() == [
        {"task_id": task_id, "rating": results[0][1]}]
