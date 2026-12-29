"""Read-only comparisons and selection on the planner's eligible, unique assets."""
from collections import deque
from math import gcd
from typing import Literal, get_args

from fastapi import APIRouter, Response
from pydantic import BaseModel, Field

from main import DB, CurrentUser
from planning import allocate_offers, candidates, fail, owner_request, user_id

router = APIRouter(prefix="/api/v1", tags=["planning"])
Strategy = Literal["cheapest", "fewest", "reserve"]


class Scenario(BaseModel):
    strategy: Strategy
    provider_count: int
    total_idr: int
    over_budget_idr: int
    shortage: int
    alternative_capacity: int = Field(description="Kapasitas dapur lain saat simulasi, belum dipesan atau dijamin.")


class Comparison(BaseModel):
    quantity: int
    unit: str
    budget_idr: int
    splittable: bool
    strategies: list[Scenario]


def _capacity(offers, splittable):
    sizes = (offer["capacity"] for offer in offers)
    return sum(sizes) if splittable else max(sizes, default=0)


def _providers(quantity, groups, strategy):
    # Each kitchen incurs its penalty just once: one participant, or its entire
    # capacity since an allocated kitchen cannot be its own independent backup.
    # For each covered quantity keep (penalty, cost, selected kitchens bit set).
    # Rate-order filling uses whole slots and at most one remainder, so all
    # optimal amounts are multiples of the common lot size.
    lot = gcd(quantity, *(s["capacity"] for slots in groups.values() for s in slots))
    quantity //= lot
    best = [(0, 0, 0)]
    for index, slots in enumerate(groups.values()):
        capacity = _capacity(slots, True) // lot
        penalty = 1 if strategy == "fewest" else capacity
        provider_bit = 1 << index
        limit = min(quantity, len(best) - 1 + capacity)
        updated = best + [None] * (limit + 1 - len(best))
        prefix = cost = 0
        for slot in slots:
            if prefix >= quantity:
                break
            rate, size = slot["rate_idr"], slot["capacity"] // lot
            # Use this kitchen's cheaper slots first. For x more units on this
            # slot, price = previous_cost + cost + x * rate. Sliding minima
            # avoid trying every split of each amount (O(slots * quantity)).
            window = deque()
            for amount in range(1, min(limit - prefix, len(best) - 1 + size) + 1):
                previous = amount - 1
                if previous < len(best):
                    weight, price, _ = best[previous]
                    entry = (weight, price - previous * rate, previous)
                    while window and window[-1] > entry:
                        window.pop()
                    window.append(entry)
                if window[0][2] < amount - size:
                    window.popleft()
                weight, price, previous = window[0]
                candidate = (weight + penalty, price + cost + amount * rate, best[previous][2] | provider_bit)
                target = prefix + amount
                if updated[target] is None or candidate < updated[target]:
                    updated[target] = candidate
            prefix += size
            cost += rate * size
        best = updated
    selected = best[quantity][2]
    return {provider for index, provider in enumerate(groups) if selected & (1 << index)}


def allocate_strategy(request, offers, strategy: Strategy):
    quantity, split = request["quantity"], request["splittable"]
    if strategy == "cheapest" or (not split and strategy == "fewest") or _capacity(offers, split) <= quantity:
        return allocate_offers(quantity, split, offers)

    groups = {}
    for offer in offers:  # candidates are in stable rate, slot order
        groups.setdefault(offer["provider_id"], []).append(offer)
    if not split:
        # For a single-slot request the best independent backup is the largest
        # eligible slot at another kitchen, never a sum of incompatible slots.
        largest = max(groups, key=lambda p: _capacity(groups[p], False))
        others = [o for o in offers if o["provider_id"] != largest]
        if quantity <= _capacity(others, False) < _capacity(groups[largest], False):
            offers = others
    elif len(groups) > 1:
        selected = _providers(quantity, groups, strategy)
        offers = [o for o in offers if o["provider_id"] in selected]
    return allocate_offers(quantity, split, offers)


@router.get("/requests/{request_id}/strategies")
def compare_strategies(request_id: int, user: CurrentUser, db: DB, response: Response) -> Comparison:
    response.headers["Cache-Control"] = "no-store"
    request = owner_request(db, request_id, user_id(db, user.username))
    if request["status"] != "published" or not db.execute(
        "SELECT deadline > clock_timestamp() AS valid FROM requests WHERE id=%s", (request_id,)
    ).fetchone()["valid"]:
        fail(409, "Permintaan tidak lagi terbuka. Perbarui daftar kebutuhan.")
    offers = candidates(db, request_id)
    scenarios = []
    for strategy in get_args(Strategy):
        allocations, shortage = allocate_strategy(request, offers, strategy)
        providers = {offer["provider_id"] for offer, _ in allocations}
        total = sum(amount * offer["rate_idr"] for offer, amount in allocations)
        alternatives = (o for o in offers if o["provider_id"] not in providers)
        scenarios.append(Scenario(
            strategy=strategy, provider_count=len(providers), total_idr=total, shortage=shortage,
            over_budget_idr=max(0, total - request["budget_idr"]),
            alternative_capacity=_capacity(alternatives, request["splittable"]),
        ))
    return Comparison(quantity=request["quantity"], unit=request["unit"], budget_idr=request["budget_idr"],
                      splittable=request["splittable"], strategies=scenarios)
