"""Deterministic allocation; caller must verify candidate eligibility."""

from dataclasses import dataclass


@dataclass(frozen=True)
class Candidate:
    slot_id: str
    capacity: int
    rate_idr: int
    shipping_idr: int = 0


def allocate(quantity: int, candidates: list[Candidate], splittable: bool) -> tuple[list[tuple[str, int, int]], int, int]:
    """Return (allocations, total with fixed slot shipping, shortage); never reserve."""
    if type(quantity) is not int or not 1 <= quantity <= 100_000 or type(splittable) is not bool:
        raise ValueError("invalid quantity or split flag")
    if any(not isinstance(c.slot_id, str) or not c.slot_id or type(c.capacity) is not int or not 0 <= c.capacity <= 100_000
           or type(c.rate_idr) is not int or not 0 <= c.rate_idr <= 100_000_000_000
           or type(c.shipping_idr) is not int or not 0 <= c.shipping_idr <= 100_000_000_000 for c in candidates):
        raise ValueError("invalid candidate")
    if len({c.slot_id for c in candidates}) != len(candidates):
        raise ValueError("duplicate slot")
    # With delivery included in the unit rate, no subset search is necessary.
    fixed_cost = any(c.shipping_idr for c in candidates)
    if not fixed_cost:
        ordered = sorted(candidates, key=lambda c: (c.rate_idr, c.slot_id))
        remaining, cost, result = quantity, 0, []
        for candidate in ordered:
            if not splittable and candidate.capacity < quantity:
                continue
            amount = min(remaining, candidate.capacity)
            if amount:
                result.append((candidate.slot_id, amount, candidate.rate_idr))
                remaining -= amount
                cost += amount * candidate.rate_idr
            if not remaining:
                break
        return result, cost, remaining

    if len(candidates) > 16:
        raise ValueError("at most 16 candidates supported with fixed shipping")
    ordered = sorted(candidates, key=lambda c: (c.rate_idr, c.slot_id))
    best = (quantity, 0, (), [])
    for mask in range(1, 1 << len(ordered)):
        if not splittable and mask.bit_count() != 1:
            continue
        remaining, cost, result = quantity, 0, []
        for index, candidate in enumerate(ordered):
            if not mask & (1 << index):
                continue
            amount = min(remaining, candidate.capacity)
            if amount:
                result.append((candidate.slot_id, amount, candidate.rate_idr))
                remaining -= amount
                cost += amount * candidate.rate_idr + candidate.shipping_idr
            if not remaining:
                break
        if not splittable and remaining:
            continue
        key = (remaining, cost, tuple(slot for slot, _, _ in result))
        if key < best[:3]:
            best = (*key, result)
    return best[3], best[1], best[0]
