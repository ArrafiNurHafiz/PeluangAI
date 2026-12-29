"""FR-020: comparisons do not write; a choice is planned again under lock."""
import pytest

from strategies import router
from test_planning import HEADERS, api, approve, offer, proposal, session


@pytest.fixture
def comparison(api):
    client, db, ids, rid = api
    client.app.include_router(router)
    session(client, "owner")
    return client, db, ids, rid, f"/api/v1/requests/{rid}"


def previews(client, url):
    response = client.get(f"{url}/strategies")
    assert response.status_code == 200
    result = response.json()
    assert (result["quantity"], result["unit"], result["budget_idr"]) == (100, "box", 1000)
    return {item["strategy"]: item for item in result["strategies"]}


def test_comparison_keeps_active_approvals_and_selected_strategy_uses_latest_rates(comparison):
    client, db, ids, rid, url = comparison
    offer(db, ids, rid, "alice", 85, 4)
    offer(db, ids, rid, "bob", 60, 6)
    asset, _ = offer(db, ids, rid, "bob", 50, 8)
    offer(db, ids, rid, "outsider", 70, 9)
    old = proposal(client, rid)
    approve(client, old["id"], "alice", "bob", "owner")
    options = previews(client, url)
    assert options["cheapest"]["total_idr"] == old["total_idr"] == 430
    assert options["cheapest"]["alternative_capacity"] == 70  # Bob's second slot is not another kitchen.
    assert options["fewest"] == {
        "strategy": "fewest", "provider_count": 1, "shortage": 0,
        "total_idr": 680, "over_budget_idr": 0, "alternative_capacity": 155,
    }
    assert client.post(f"{url}/proposals?strategy=bad", headers=HEADERS).status_code == 422
    assert client.get(f"/api/v1/proposals/{old['id']}").json()["can_confirm"]
    assert db.execute("SELECT count(*) AS n FROM proposals").fetchone()["n"] == 1
    assert db.execute("SELECT sum(reserved) AS n FROM slots").fetchone()["n"] == 0

    db.execute("UPDATE profiles SET rate_idr=10 WHERE asset_id=%s", (asset,))
    response = client.post(f"{url}/proposals?strategy=fewest", headers=HEADERS)
    assert response.status_code == 201
    plan = response.json()
    assert plan["version"] == old["version"] + 1 and plan["total_idr"] == 760
    assert [(a["provider_id"], a["quantity"]) for a in plan["allocations"]] == [(ids["bob"], 60), (ids["bob"], 40)]
    assert plan["decisions"] == [] and not plan["can_confirm"]
    assert client.get(f"/api/v1/proposals/{old['id']}").json()["status"] == "invalid"
    approve(client, plan["id"], "bob", "owner")
    assert client.get(f"/api/v1/proposals/{plan['id']}").json()["can_confirm"]


def test_reserve_leaves_real_capacity_outside_the_plan_even_when_it_costs_more(comparison):
    client, db, ids, rid, url = comparison
    shared, slot = offer(db, ids, rid, "alice", 145, 2)
    offer(db, ids, rid, "bob", 145, 3, shared)
    db.execute("UPDATE slots SET reserved=15 WHERE id=%s", (slot,))
    offer(db, ids, rid, "bob", 40, 10)
    offer(db, ids, rid, "outsider", 60, 11)
    options = previews(client, url)
    assert options["fewest"]["alternative_capacity"] == 100
    assert options["reserve"]["alternative_capacity"] == 130
    assert options["reserve"]["total_idr"] == 1060 and options["reserve"]["over_budget_idr"] == 60
    plan = client.post(f"{url}/proposals?strategy=reserve", headers=HEADERS).json()
    assert plan["total_idr"] == 1060
    assert {a["provider_id"] for a in plan["allocations"]} == {ids["bob"], ids["outsider"]}
    approve(client, plan["id"], "bob", "outsider", "owner")
    assert client.post(f"/api/v1/proposals/{plan['id']}/confirm",
                       headers={**HEADERS, "Idempotency-Key": "reserve"}).status_code == 409
    assert db.execute("SELECT sum(reserved) AS n FROM slots").fetchone()["n"] == 15


def test_reserve_finds_exact_fit_not_greedy_smallest_first(comparison):
    client, db, ids, rid, url = comparison
    offer(db, ids, rid, "alice", 35, 1)
    offer(db, ids, rid, "bob", 40, 2)
    offer(db, ids, rid, "outsider", 60, 3)
    options = previews(client, url)
    assert options["cheapest"]["alternative_capacity"] == 0
    assert options["reserve"]["alternative_capacity"] == 35
    assert options["reserve"]["total_idr"] == 260


def test_unsplit_never_stitches_slots_or_counts_spare_as_guaranteed(comparison):
    client, db, ids, rid, url = comparison
    db.execute("UPDATE requests SET splittable=false WHERE id=%s", (rid,))
    offer(db, ids, rid, "alice", 60, 2)
    offer(db, ids, rid, "alice", 70, 3)
    offer(db, ids, rid, "bob", 40, 5)
    offer(db, ids, rid, "outsider", 55, 7)
    for row in previews(client, url).values():
        assert row["shortage"] == 30 and row["total_idr"] == 210
        assert row["provider_count"] == 1 and row["alternative_capacity"] == 55
    plan = client.post(f"{url}/proposals?strategy=reserve", headers=HEADERS).json()
    assert plan["shortage"] == 30 and len(plan["allocations"]) == 1


def test_fewest_breaks_ties_by_real_cost_then_stable_slot_order(comparison):
    client, db, ids, rid, url = comparison
    offer(db, ids, rid, "alice", 90, 1)
    offer(db, ids, rid, "alice", 100, 100)
    _, first = offer(db, ids, rid, "bob", 105, 8)
    offer(db, ids, rid, "outsider", 110, 8)
    options = previews(client, url)
    assert options["fewest"]["total_idr"] == 800  # Alice's cheapest 90 do not cover all 100.
    for _ in range(2):
        plan = client.post(f"{url}/proposals?strategy=fewest", headers=HEADERS).json()
        assert [(a["slot_id"], a["quantity"]) for a in plan["allocations"]] == [(first, 100)]


def test_unsplit_reserve_preserves_largest_independent_slot(comparison):
    client, db, ids, rid, url = comparison
    db.execute("UPDATE requests SET splittable=false WHERE id=%s", (rid,))
    offer(db, ids, rid, "alice", 160, 1)
    offer(db, ids, rid, "alice", 120, 2)
    offer(db, ids, rid, "bob", 105, 7)
    options = previews(client, url)
    assert options["cheapest"]["alternative_capacity"] == 105
    assert options["reserve"]["alternative_capacity"] == 160
    assert options["reserve"]["total_idr"] == 700


def test_empty_comparison_access_and_closed_request(comparison):
    client, db, ids, rid, url = comparison
    for row in previews(client, url).values():
        assert row["shortage"] == 100 and row["provider_count"] == row["total_idr"] == row["alternative_capacity"] == 0
    session(client, "outsider")
    assert client.get(f"{url}/strategies").status_code == 403
    assert client.post(f"{url}/proposals?strategy=fewest", headers=HEADERS).status_code == 403
    session(client, "owner")
    db.execute("UPDATE requests SET deadline=now() WHERE id=%s", (rid,))
    assert client.get(f"{url}/strategies").status_code == 409
    assert client.post(f"{url}/proposals?strategy=reserve", headers=HEADERS).status_code == 409
    assert db.execute("SELECT count(*) AS n FROM proposals").fetchone()["n"] == 0
