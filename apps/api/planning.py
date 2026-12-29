"""Versioned plans, atomic reservations, and participant-only fulfilment."""
from typing import Annotated, Literal

from fastapi import APIRouter, Depends, Header, HTTPException
from pydantic import AwareDatetime, BaseModel, ConfigDict, Field, field_validator

from main import DB, CurrentUser, csrf
from profiles import Rate
from recovery import WaiverDecision, catering, check_recovery, lock_recovery_family
from requests_api import AVAILABLE, MATCH_TERMS

router = APIRouter(prefix="/api/v1", tags=["planning"])


class Decision(BaseModel):
    model_config = ConfigDict(extra="forbid")
    approved: bool = Field(strict=True)


class PriceOffer(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    slot_id: int = Field(gt=0, le=2**63 - 1, strict=True)
    rate_idr: Rate
    note: str = Field(default="", max_length=300, pattern=r"^[^\x00]*$")


class Inspection(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    submitted_at: AwareDatetime | None
    received_quantity: int = Field(strict=True, ge=0, le=100000)
    packaging_ok: bool = Field(strict=True)
    standard_ok: bool = Field(strict=True)
    note: str = Field(default="", max_length=500, pattern=r"^[^\x00]*$")


class TaskUpdate(BaseModel):
    model_config = ConfigDict(extra="forbid")
    action: Literal["submit", "accept", "revise"]
    inspection: Inspection | None = None


class IncidentInput(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    description: str = Field(min_length=1, max_length=4000)
    completed_quantity: int = Field(ge=0, le=100000, strict=True)
    resolution: str = Field(min_length=1, max_length=4000)
    waive_cost: bool = Field(default=False, strict=True)

    @field_validator("description", "resolution")
    @classmethod
    def reject_nul(cls, value: str) -> str:
        if "\x00" in value:
            raise ValueError("NUL is not allowed")
        return value


def fail(status: int, detail: str):
    raise HTTPException(status_code=status, detail=detail)


def user_id(db, username: str) -> int:
    row = db.execute("SELECT id FROM users WHERE username = %s", (username,)).fetchone()
    if row is None:
        fail(401, "Session user no longer exists")
    return row["id"]


def owner_request(db, request_id: int, uid: int, lock: bool = False):
    sql = "SELECT * FROM requests WHERE id = %s" + (" FOR UPDATE" if lock else "")
    row = db.execute(sql, (request_id,)).fetchone()
    if row is None:
        fail(404, "Request not found")
    if row["owner_id"] != uid:
        fail(403, "Only the requester may perform this action")
    return row


# Validate a signed allocation against its own offer, not a later, cheaper bid
# on the same shared slot. Only new plans and agent searches rank the offers.
ELIGIBLE_OFFERS = f"""
        SELECT r.id AS request_id, s.id AS slot_id, s.asset_id, p.user_id AS provider_id,
               p.id AS profile_id, s.capacity - s.reserved AS capacity,
               p.rate_idr, s.starts_at AS slot_start, s.ends_at AS slot_end,
               s.capacity AS slot_capacity
        FROM requests r
        JOIN interests i ON i.request_id = r.id AND i.user_id <> r.owner_id
        JOIN slots s ON s.id = i.slot_id
        JOIN assets a ON a.id = s.asset_id
        JOIN asset_access aa ON aa.asset_id = s.asset_id AND aa.user_id = i.user_id
        JOIN profiles p ON p.asset_id = s.asset_id AND p.user_id = i.user_id
        WHERE {MATCH_TERMS} AND {AVAILABLE}
"""


def candidates(db, request_id: int):
    return db.execute(f"""
        SELECT * FROM (
            SELECT DISTINCT ON (asset_id) * FROM (
                {ELIGIBLE_OFFERS} AND r.id = %s AND r.deadline > clock_timestamp()
            ) offers
            ORDER BY asset_id, rate_idr, slot_id, provider_id, profile_id
        ) ranked ORDER BY rate_idr, slot_id
    """, (request_id,)).fetchall()


def eligible_candidates(db, request_id: int, username: str):
    """Return actual interested and eligible offers, only to the requester."""
    row = owner_request(db, request_id, user_id(db, username))
    if row["status"] != "published":
        fail(409, "Request is not published")
    return candidates(db, request_id)


def lock_interested_assets(db, request_id: int):
    # Interests are protected by the request lock. Lock even currently ineligible
    # assets so a concurrent profile/access edit cannot race selection.
    db.execute("""
        SELECT a.id FROM assets a WHERE a.id IN (
          SELECT s.asset_id FROM interests i JOIN slots s ON s.id = i.slot_id
          WHERE i.request_id = %s
        ) ORDER BY a.id FOR UPDATE
    """, (request_id,)).fetchall()


def allocate_offers(quantity: int, splittable: bool, offers: list[dict]):
    """Allocate the unique slots returned by candidates, in rate/ID order."""
    if not splittable and offers:
        sufficient = next((o for o in offers if o["capacity"] >= quantity), None)
        best = sufficient or max(offers, key=lambda o: o["capacity"])
        amount = min(quantity, best["capacity"])
        return [(best, amount)], quantity - amount
    remaining = quantity
    result = []
    for offer in offers:
        amount = min(remaining, offer["capacity"])
        if amount:
            result.append((offer, amount))
            remaining -= amount
        if not remaining:
            break
    return result, remaining


# The same predicate is used for history, decisions and locked confirmation.
PROPOSAL_STATUS = f"""
    CASE WHEN p.status <> 'active' THEN p.status
         WHEN p.expires_at <= clock_timestamp() OR r.deadline <= clock_timestamp() THEN 'expired'
         WHEN r.status <> 'published' OR p.request_snapshot <> (to_jsonb(r) - 'status')
           OR EXISTS (
               SELECT 1 FROM proposal_allocations a
               WHERE a.proposal_id=p.id AND NOT EXISTS (
                   SELECT 1 FROM ({ELIGIBLE_OFFERS}) e
                   WHERE e.request_id=p.request_id AND e.slot_id=a.slot_id
                     AND e.provider_id=a.provider_id AND e.profile_id=a.profile_id
                     AND e.asset_id=a.asset_id AND e.rate_idr=COALESCE(a.profile_rate_idr, a.rate_idr)
                     AND e.slot_start=a.slot_start AND e.slot_end=a.slot_end
                     AND e.slot_capacity=a.slot_capacity AND e.capacity>=a.quantity
               )
           ) THEN 'invalid'
         ELSE 'active'
    END
"""

WORK_TERMS = """
    p.request_snapshot->>'category' AS category,
    p.request_snapshot->>'region' AS region,
    p.request_snapshot->>'specification' AS specification,
    p.request_snapshot->>'quality_standard' AS quality_standard,
    (p.request_snapshot->>'recovery_incident_id')::bigint AS recovery_incident_id,
    p.request_snapshot->>'unit' AS unit,
    (p.request_snapshot->>'starts_at')::timestamptz AS starts_at,
    (p.request_snapshot->>'ends_at')::timestamptz AS ends_at
"""


def _confirmation_problem(proposal, request, allocations, decisions):
    if proposal["shortage"] or proposal["total_idr"] > request["budget_idr"]:
        return "Proposal cannot be confirmed"
    if sum(a["quantity"] for a in allocations) != request["quantity"] or (not request["splittable"] and len(allocations) != 1):
        return "Allocation no longer satisfies request"
    if sum(a["quantity"] * a["rate_idr"] for a in allocations) != proposal["total_idr"]:
        return "Allocation total changed"
    required = {request["owner_id"], *(a["provider_id"] for a in allocations)}
    if not required <= {d["user_id"] for d in decisions if d["approved"]}:
        return "Approvals are incomplete"
    return None


def proposal_view(db, proposal_id: int, uid: int):
    proposal = db.execute(f"""
        SELECT p.id, p.request_id, p.version,
               {PROPOSAL_STATUS} AS status, p.expires_at,
               p.total_idr, p.shortage, p.created_at, r.owner_id,
               (p.request_snapshot->>'quantity')::integer AS quantity,
               (p.request_snapshot->>'budget_idr')::bigint AS budget_idr,
               {WORK_TERMS},
               (p.request_snapshot->>'deadline')::timestamptz AS deadline,
               (p.request_snapshot->>'splittable')::boolean AS splittable
        FROM proposals p JOIN requests r ON r.id = p.request_id WHERE p.id = %s
    """, (proposal_id,)).fetchone()
    if proposal is None:
        fail(404, "Proposal not found")
    is_owner = proposal["owner_id"] == uid
    allocations = db.execute("""
        SELECT slot_id, provider_id, quantity, rate_idr, profile_rate_idr, note FROM proposal_allocations
        WHERE proposal_id=%s AND (%s OR provider_id=%s) ORDER BY rate_idr, slot_id
    """, (proposal_id, is_owner, uid)).fetchall()
    if not is_owner and not allocations:
        fail(403, "Not a proposal participant")
    if not is_owner:
        # A provider should not infer other providers' rates or total margins.
        proposal.pop("total_idr")
        proposal.pop("budget_idr")
    else:
        proposal["over_budget_idr"] = max(0, proposal["total_idr"] - proposal["budget_idr"])
        proposal["savings_idr"] = sum(
            (a["profile_rate_idr"] - a["rate_idr"]) * a["quantity"]
            for a in allocations if a["profile_rate_idr"] is not None
        )
    proposal["allocations"] = allocations
    proposal["decisions"] = db.execute("""
        SELECT user_id, approved, decided_at FROM proposal_decisions
        WHERE proposal_id=%s AND (%s OR user_id=%s) ORDER BY user_id
    """, (proposal_id, is_owner, uid)).fetchall()
    proposal["is_owner"] = is_owner
    proposal["can_confirm"] = (
        is_owner and proposal["status"] == "active"
        and _confirmation_problem(proposal, proposal, allocations, proposal["decisions"]) is None
    )
    return proposal


def lock_proposal_request(db, proposal_id: int):
    row = db.execute("SELECT request_id FROM proposals WHERE id=%s", (proposal_id,)).fetchone()
    if row is None:
        fail(404, "Proposal not found")
    request = db.execute("SELECT * FROM requests WHERE id=%s FOR UPDATE", (row["request_id"],)).fetchone()
    return request


def active_proposal(db, proposal_id: int):
    row = db.execute(f"""
        SELECT p.shortage, p.total_idr, {PROPOSAL_STATUS} AS status
        FROM proposals p JOIN requests r ON r.id=p.request_id WHERE p.id=%s FOR UPDATE OF p
    """, (proposal_id,)).fetchone()
    if row is None:
        fail(404, "Proposal not found")
    if row["status"] != "active":
        fail(409, "Proposal is no longer active")
    return row


@router.post("/requests/{request_id}/proposals", dependencies=[Depends(csrf)], status_code=201)
def create_proposal(request_id: int, user: CurrentUser, db: DB,
                    strategy: Literal["cheapest", "fewest", "reserve"] = "cheapest"):
    from strategies import allocate_strategy

    uid = user_id(db, user.username)
    request = owner_request(db, request_id, uid, lock=True)
    if request["status"] != "published" or not db.execute("SELECT deadline > clock_timestamp() AS valid FROM requests WHERE id=%s", (request_id,)).fetchone()["valid"]:
        fail(409, "Request is not open")
    lock_interested_assets(db, request_id)
    offers = candidates(db, request_id)
    allocations, shortage = allocate_strategy(request, offers, strategy)
    total = sum(amount * offer["rate_idr"] for offer, amount in allocations)
    proposal_id = _new_version(db, request_id, total, shortage)
    for offer, amount in allocations:
        db.execute("""
            INSERT INTO proposal_allocations(proposal_id, slot_id, asset_id, profile_id, provider_id, quantity, rate_idr, slot_start, slot_end, slot_capacity)
            VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)
        """, (proposal_id, offer["slot_id"], offer["asset_id"], offer["profile_id"], offer["provider_id"], amount, offer["rate_idr"], offer["slot_start"], offer["slot_end"], offer["slot_capacity"]))
    return proposal_view(db, proposal_id, uid)


def _new_version(db, request_id, total, shortage):
    # Both paths hold the request and asset locks. Decisions belong to the old ID.
    db.execute("UPDATE proposals SET status='invalid' WHERE request_id=%s AND status='active'", (request_id,))
    proposal = db.execute("""
        INSERT INTO proposals(request_id, version, status, request_snapshot, expires_at, total_idr, shortage)
        SELECT r.id, COALESCE((SELECT MAX(version) FROM proposals WHERE request_id=r.id),0)+1,
               'active', to_jsonb(r) - 'status', LEAST(clock_timestamp()+interval '30 minutes', r.deadline), %s, %s
        FROM requests r WHERE r.id=%s AND r.deadline > clock_timestamp() RETURNING id
    """, (total, shortage, request_id)).fetchone()
    if proposal is None:
        fail(409, "Request is not open")
    return proposal["id"]


@router.post("/proposals/{proposal_id}/offers", dependencies=[Depends(csrf)], status_code=201)
def offer_price(proposal_id: int, payload: PriceOffer, user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    request = lock_proposal_request(db, proposal_id)
    part = db.execute("""
        SELECT quantity, rate_idr FROM proposal_allocations
        WHERE proposal_id=%s AND slot_id=%s AND provider_id=%s
    """, (proposal_id, payload.slot_id, uid)).fetchone()
    if part is None:
        fail(403, "Only the allocated provider may offer a price")
    lock_interested_assets(db, request["id"])
    plan = active_proposal(db, proposal_id)
    if payload.rate_idr >= part["rate_idr"]:
        fail(422, "Offer must lower the current price")
    saving = (part["rate_idr"] - payload.rate_idr) * part["quantity"]
    new_id = _new_version(db, request["id"], plan["total_idr"] - saving, plan["shortage"])
    # Re-ranking here could grant the cheaper price for a different quantity.
    db.execute("""
        INSERT INTO proposal_allocations(proposal_id, slot_id, asset_id, profile_id, provider_id,
            quantity, slot_start, slot_end, slot_capacity, rate_idr, profile_rate_idr, note)
        SELECT %(new)s, slot_id, asset_id, profile_id, provider_id, quantity, slot_start, slot_end, slot_capacity,
            CASE WHEN slot_id=%(slot)s THEN %(rate)s ELSE rate_idr END,
            CASE WHEN slot_id=%(slot)s THEN COALESCE(profile_rate_idr, rate_idr) ELSE profile_rate_idr END,
            CASE WHEN slot_id=%(slot)s THEN %(note)s ELSE note END
        FROM proposal_allocations WHERE proposal_id=%(old)s
    """, {"new": new_id, "old": proposal_id, "slot": payload.slot_id,
          "rate": payload.rate_idr, "note": payload.note or None})
    return proposal_view(db, new_id, uid)


@router.get("/proposals")
def list_proposals(user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    rows = db.execute("""
        SELECT p.id FROM proposals p JOIN requests r ON r.id=p.request_id
        WHERE r.owner_id=%s OR EXISTS
          (SELECT 1 FROM proposal_allocations a WHERE a.proposal_id=p.id AND a.provider_id=%s)
        ORDER BY p.id DESC
    """, (uid, uid)).fetchall()
    return [proposal_view(db, row["id"], uid) for row in rows]


@router.get("/proposals/{proposal_id}")
def get_proposal(proposal_id: int, user: CurrentUser, db: DB):
    return proposal_view(db, proposal_id, user_id(db, user.username))


@router.post("/proposals/{proposal_id}/decision", dependencies=[Depends(csrf)])
def decide_proposal(proposal_id: int, payload: Decision, user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    request = lock_proposal_request(db, proposal_id)
    if request["owner_id"] != uid and not db.execute("SELECT 1 FROM proposal_allocations WHERE proposal_id=%s AND provider_id=%s", (proposal_id, uid)).fetchone():
        fail(403, "Not a proposal participant")
    lock_interested_assets(db, request["id"])
    active_proposal(db, proposal_id)
    db.execute("""
        INSERT INTO proposal_decisions(proposal_id,user_id,approved) VALUES (%s,%s,%s)
        ON CONFLICT (proposal_id,user_id) DO UPDATE SET approved=EXCLUDED.approved, decided_at=clock_timestamp()
    """, (proposal_id, uid, payload.approved))
    if not payload.approved:
        db.execute("UPDATE proposals SET status='invalid' WHERE id=%s", (proposal_id,))
    return proposal_view(db, proposal_id, uid)


@router.post("/proposals/{proposal_id}/confirm", dependencies=[Depends(csrf)])
def confirm_proposal(proposal_id: int, user: CurrentUser, db: DB,
                     idempotency_key: Annotated[str, Header(alias="Idempotency-Key", min_length=1, max_length=128)]):
    uid = user_id(db, user.username)
    request = lock_proposal_request(db, proposal_id)
    if request["owner_id"] != uid:
        fail(403, "Only the requester may confirm")
    previous = db.execute("SELECT id, proposal_id FROM orders WHERE owner_id=%s AND idempotency_key=%s", (uid, idempotency_key)).fetchone()
    if previous:
        if previous["proposal_id"] != proposal_id:
            fail(409, "Idempotency key already used")
        return {"order_id": previous["id"]}
    if db.execute("SELECT 1 FROM orders WHERE request_id=%s", (request["id"],)).fetchone():
        fail(409, "Request already confirmed")
    if request["recovery_incident_id"] is not None:
        lock_recovery_family(db, request["id"])
    lock_interested_assets(db, request["id"])
    # All slot locks precede proposal lock, matching asset-change triggers.
    db.execute("SELECT s.id FROM slots s JOIN proposal_allocations a ON a.slot_id=s.id WHERE a.proposal_id=%s ORDER BY s.id FOR UPDATE OF s", (proposal_id,)).fetchall()
    proposal = active_proposal(db, proposal_id)
    allocations = db.execute("""
        SELECT slot_id, provider_id, quantity, rate_idr FROM proposal_allocations
        WHERE proposal_id=%s ORDER BY slot_id
    """, (proposal_id,)).fetchall()
    decisions = db.execute("SELECT user_id, approved FROM proposal_decisions WHERE proposal_id=%s", (proposal_id,)).fetchall()
    problem = _confirmation_problem(proposal, request, allocations, decisions)
    if problem:
        fail(409, problem)
    # Serialize the owner's keys without blocking FK checks when two users
    # simultaneously confirm different requests for each other's work.
    db.execute("SELECT id FROM users WHERE id=%s FOR NO KEY UPDATE", (uid,))
    previous = db.execute("SELECT id,proposal_id FROM orders WHERE owner_id=%s AND idempotency_key=%s", (uid, idempotency_key)).fetchone()
    if previous:
        if previous["proposal_id"] != proposal_id:
            fail(409, "Idempotency key already used")
        return {"order_id": previous["id"]}
    if request["recovery_incident_id"] is not None:
        check_recovery(db, request, proposal["total_idr"])
    valid = db.execute("""
        SELECT p.expires_at > clock_timestamp() AND r.deadline > clock_timestamp() AS valid
        FROM proposals p JOIN requests r ON r.id=p.request_id WHERE p.id=%s
    """, (proposal_id,)).fetchone()["valid"]
    if not valid:
        fail(409, "Proposal is no longer active")
    order = db.execute("INSERT INTO orders(request_id,proposal_id,owner_id,idempotency_key,status) VALUES (%s,%s,%s,%s,'active') RETURNING id", (request["id"], proposal_id, uid, idempotency_key)).fetchone()
    for allocation in allocations:
        updated = db.execute("UPDATE slots SET reserved=reserved+%s WHERE id=%s AND reserved+%s<=capacity RETURNING id", (allocation["quantity"], allocation["slot_id"], allocation["quantity"])).fetchone()
        if not updated:
            fail(409, "Capacity changed")
        reservation = db.execute("INSERT INTO reservations(order_id,slot_id,quantity) VALUES (%s,%s,%s) RETURNING id", (order["id"], allocation["slot_id"], allocation["quantity"])).fetchone()
        db.execute("INSERT INTO tasks(order_id,reservation_id,provider_id,quantity,status) VALUES (%s,%s,%s,%s,'assigned')", (order["id"], reservation["id"], allocation["provider_id"], allocation["quantity"]))
    db.execute("UPDATE proposals SET status='confirmed' WHERE id=%s", (proposal_id,))
    # A later release must not silently restore approvals for displaced work.
    db.execute("""
        UPDATE proposals SET status='invalid' WHERE id IN (
            SELECT p.id FROM proposals p WHERE p.status='active' AND EXISTS (
                SELECT 1 FROM proposal_allocations a
                JOIN proposal_allocations booked ON booked.asset_id=a.asset_id AND booked.proposal_id=%s
                JOIN slots s ON s.id=a.slot_id
                WHERE a.proposal_id=p.id AND (
                    %s OR (a.slot_id=booked.slot_id AND s.capacity-s.reserved < a.quantity)
                )
            ) ORDER BY p.id FOR UPDATE
        )
    """, (proposal_id, request["unit"].lower() == "hari"))
    db.execute("UPDATE requests SET status='confirmed' WHERE id=%s", (request["id"],))
    return {"order_id": order["id"]}


def _orders(db, uid: int, order_id: int | None = None):
    # Filter the tasks before aggregation, including on list and action responses.
    return db.execute(f"""
        SELECT o.id, o.request_id, o.owner_id, o.status, o.created_at,
               o.owner_id=%(uid)s AS is_owner, o.proposal_id, p.version, {WORK_TERMS},
               jsonb_agg(jsonb_build_object(
                   'id', t.id, 'provider_id', t.provider_id, 'quantity', t.quantity,
                   'status', t.status, 'slot_id', r.slot_id, 'released', r.released,
                   'original_quantity', r.quantity, 'returned_at', r.returned_at,
                   'stage', t.stage, 'submitted_at', t.submitted_at, 'accepted_at', t.accepted_at,
                   'has_open_incident', i.id IS NOT NULL, 'warning', risk.warning,
                   'review', CASE WHEN tr.task_id IS NOT NULL THEN
                       jsonb_build_object('rating', tr.rating, 'comment', tr.comment) END,
                   'checkpoints', COALESCE((
                       SELECT jsonb_agg(jsonb_build_object('stage', c.stage, 'recorded_at', c.recorded_at)
                                        ORDER BY c.recorded_at)
                       FROM task_progress c WHERE c.task_id=t.id
                   ), '[]'::jsonb),
                   'inspections', COALESCE((
                       SELECT jsonb_agg(to_jsonb(h) - 'task_id' - 'id' ORDER BY h.id)
                       FROM task_inspections h WHERE h.task_id=t.id
                   ), '[]'::jsonb)
               ) ORDER BY (i.id IS NOT NULL) DESC, (risk.warning IS NOT NULL) DESC, t.id) AS tasks
        FROM orders o JOIN proposals p ON p.id=o.proposal_id
        JOIN tasks t ON t.order_id=o.id JOIN reservations r ON r.id=t.reservation_id
        LEFT JOIN incidents i ON i.task_id=t.id AND i.status='open'
        LEFT JOIN task_reviews tr ON tr.task_id=t.id
        CROSS JOIN LATERAL (
            SELECT (p.request_snapshot->>'ends_at')::timestamptz AS due,
                   (p.request_snapshot->>'starts_at')::timestamptz AS starts
        ) schedule
        CROSS JOIN LATERAL (
            SELECT CASE
                WHEN t.status IN ('accepted','cancelled') OR i.id IS NOT NULL
                  OR lower(p.request_snapshot->>'unit')='hari' THEN NULL
                WHEN t.status='submitted' THEN CASE WHEN t.submitted_at > schedule.due THEN 'submitted_late' END
                WHEN t.status='assigned' AND t.stage='pending' THEN CASE
                    WHEN statement_timestamp() > schedule.due THEN 'overdue_unreported'
                    WHEN statement_timestamp() >= schedule.starts THEN 'unreported' END
                WHEN statement_timestamp() > schedule.due THEN 'overdue'
                WHEN statement_timestamp() >= schedule.due - interval '30 minutes' THEN 'due_soon'
            END AS warning
        ) risk
        WHERE (o.owner_id=%(uid)s OR t.provider_id=%(uid)s)
          AND (%(order_id)s::bigint IS NULL OR o.id=%(order_id)s)
        GROUP BY o.id, p.id ORDER BY o.id DESC
    """, {"uid": uid, "order_id": order_id}).fetchall()


def order_view(db, order_id: int, uid: int):
    orders = _orders(db, uid, order_id)
    if orders:
        return orders[0]
    if not db.execute("SELECT 1 FROM orders WHERE id=%s", (order_id,)).fetchone():
        fail(404, "Order not found")
    fail(403, "Not an order participant")


@router.get("/orders")
def list_orders(user: CurrentUser, db: DB):
    return _orders(db, user_id(db, user.username))


@router.get("/orders/{order_id}")
def get_order(order_id: int, user: CurrentUser, db: DB):
    return order_view(db, order_id, user_id(db, user.username))


def locked_task(db, task_id: int):
    # Consistent order lock serializes task completion and incident resolution.
    task = db.execute("SELECT order_id FROM tasks WHERE id=%s", (task_id,)).fetchone()
    if task is None:
        fail(404, "Task not found")
    order = db.execute("SELECT * FROM orders WHERE id=%s FOR UPDATE", (task["order_id"],)).fetchone()
    task = db.execute("SELECT * FROM tasks WHERE id=%s FOR UPDATE", (task_id,)).fetchone()
    return order, task


def finish_order_if_complete(db, order_id: int):
    db.execute("""UPDATE orders SET status='completed' WHERE id=%s
                  AND NOT EXISTS (SELECT 1 FROM tasks WHERE order_id=%s AND status <> 'accepted')
                  AND NOT EXISTS (SELECT 1 FROM reservations WHERE order_id=%s AND released > 0)""",
               (order_id, order_id, order_id))


@router.post("/tasks/{task_id}/transition", dependencies=[Depends(csrf)])
def transition_task(task_id: int, payload: TaskUpdate, user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    order, task = locked_task(db, task_id)
    actor = task["provider_id"] if payload.action == "submit" else order["owner_id"]
    if uid != actor:
        fail(403, "Not authorized for this task action")
    if db.execute("SELECT 1 FROM incidents WHERE task_id=%s AND status='open'", (task_id,)).fetchone():
        fail(409, "Resolve the open incident first")
    check = payload.inspection
    if payload.action == "submit" and task["status"] in ("assigned", "revision"):
        if check is not None:
            fail(422, "Pemeriksaan hanya dapat diisi penerima.")
        db.execute("UPDATE tasks SET status='submitted', submitted_at=clock_timestamp() WHERE id=%s", (task_id,))
    elif payload.action in ("accept", "revise") and task["status"] == "submitted":
        accepting = payload.action == "accept"
        if check is None:
            standard = db.execute("SELECT request_snapshot->>'quality_standard' AS value FROM proposals WHERE id=%s",
                                  (order["proposal_id"],)).fetchone()["value"]
            if standard is not None:
                fail(422, "Periksa jumlah, kemasan, dan kesesuaian sebelum mengambil keputusan.")
        else:
            if check.submitted_at != task["submitted_at"]:
                fail(409, "Hasil sudah berubah. Perbarui pesanan dan periksa kembali.")
            passed = check.received_quantity == task["quantity"] and check.packaging_ok and check.standard_ok
            if accepting != passed:
                fail(422, "Terima hasil hanya jika semua pemeriksaan sesuai. Jika tidak, minta revisi.")
            db.execute("""
                INSERT INTO task_inspections(task_id, submitted_at, expected_quantity, received_quantity,
                                             packaging_ok, standard_ok, note)
                VALUES (%s, %s, %s, %s, %s, %s, %s)
            """, (task_id, task["submitted_at"], task["quantity"], check.received_quantity,
                  check.packaging_ok, check.standard_ok, check.note))
        if accepting:
            db.execute("UPDATE tasks SET status='accepted', accepted_at=clock_timestamp() WHERE id=%s", (task_id,))
        else:
            db.execute("UPDATE tasks SET status='revision' WHERE id=%s", (task_id,))
    else:
        fail(409, "Invalid task transition")
    if payload.action == "accept":
        finish_order_if_complete(db, order["id"])
        # A release alone cannot complete an order. Serialize the last
        # handoffs across siblings before counting accepted portions.
        family = db.execute("""
            SELECT coalesce(r.recovery_root_id, r.id) AS root_id FROM requests r
            WHERE r.id=%s AND (r.recovery_root_id IS NOT NULL OR EXISTS (
                SELECT FROM requests child WHERE child.recovery_root_id=r.id))
        """, (order["request_id"],)).fetchone()
        if family:
            root = family["root_id"]
            lock_recovery_family(db, root)
            db.execute("""
                UPDATE orders SET status='completed' WHERE status='active'
                  AND request_id IN (SELECT id FROM requests WHERE id=%(root)s OR recovery_root_id=%(root)s)
                  AND (SELECT quantity FROM requests WHERE id=%(root)s) = (
                      SELECT sum(t.quantity) FROM tasks t JOIN orders o ON o.id=t.order_id
                      JOIN requests r ON r.id=o.request_id
                      WHERE t.status='accepted' AND (r.id=%(root)s OR r.recovery_root_id=%(root)s))
            """, {"root": root})
    return order_view(db, order["id"], uid)


def _release_capacity(db, slot_id, quantity):
    db.execute("SELECT a.id FROM assets a JOIN slots s ON s.asset_id=a.id WHERE s.id=%s FOR UPDATE OF a", (slot_id,))
    slot = db.execute("UPDATE slots SET reserved=reserved-%s WHERE id=%s AND reserved >= %s RETURNING id",
                      (quantity, slot_id, quantity)).fetchone()
    if not slot:
        fail(409, "Reservation cannot be released")


@router.post("/tasks/{task_id}/return", dependencies=[Depends(csrf)])
def record_return(task_id: int, user: CurrentUser, db: DB) -> dict:
    uid = user_id(db, user.username)
    order, task = locked_task(db, task_id)
    if uid != task["provider_id"]:
        fail(403, "Only the assigned provider may record a return")
    rental = db.execute("""
        SELECT r.id, r.slot_id, r.quantity - r.released AS held, r.returned_at,
               (p.request_snapshot->>'starts_at')::timestamptz <= clock_timestamp() AS started
        FROM reservations r JOIN orders o ON o.id=r.order_id JOIN proposals p ON p.id=o.proposal_id
        WHERE r.id=%s AND lower(p.request_snapshot->>'unit')='hari' FOR UPDATE OF r
    """, (task["reservation_id"],)).fetchone()
    if not rental:
        fail(409, "Task is not a rental")
    if rental["returned_at"] is None:
        if not rental["started"] and task["status"] != "cancelled":
            fail(409, "Rental has not started")
        if db.execute("SELECT 1 FROM incidents WHERE task_id=%s AND status='open'", (task_id,)).fetchone():
            fail(409, "Resolve the open incident first")
        _release_capacity(db, rental["slot_id"], rental["held"])
        db.execute("UPDATE reservations SET returned_at=clock_timestamp() WHERE id=%s", (rental["id"],))
    return order_view(db, order["id"], uid)


@router.post("/tasks/{task_id}/incidents", dependencies=[Depends(csrf)], status_code=201)
def create_incident(task_id: int, payload: IncidentInput, user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    order, task = locked_task(db, task_id)
    if uid not in (order["owner_id"], task["provider_id"]):
        fail(403, "Not a task participant")
    if task["status"] in ("accepted", "cancelled") or payload.completed_quantity > task["quantity"]:
        fail(409, "Incident cannot change this task")
    if db.execute("SELECT 1 FROM reservations WHERE id=%s AND returned_at IS NOT NULL",
                  (task["reservation_id"],)).fetchone():
        fail(409, "Rental already returned")
    if db.execute("SELECT 1 FROM incidents WHERE task_id=%s AND status='open'", (task_id,)).fetchone():
        fail(409, "Task already has an open incident")
    if payload.waive_cost:
        request = db.execute("SELECT category,unit FROM requests WHERE id=%s", (order["request_id"],)).fetchone()
        if payload.completed_quantity == task["quantity"] or not catering(request["category"], request["unit"]):
            fail(409, "Biaya hanya dapat dibebaskan untuk porsi katering yang dilepas.")
    incident = db.execute("""
        INSERT INTO incidents(task_id,created_by,description,completed_quantity,resolution,waive_cost,status)
        VALUES (%s,%s,%s,%s,%s,%s,'open') RETURNING *
    """, (task_id, uid, payload.description, payload.completed_quantity, payload.resolution, payload.waive_cost)).fetchone()
    return incident


@router.get("/tasks/{task_id}/incidents")
def list_incidents(task_id: int, user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    row = db.execute("SELECT t.provider_id,o.owner_id FROM tasks t JOIN orders o ON o.id=t.order_id WHERE t.id=%s", (task_id,)).fetchone()
    if row is None:
        fail(404, "Task not found")
    if uid not in (row["owner_id"], row["provider_id"]):
        fail(403, "Not a task participant")
    return db.execute("""
        SELECT i.*,a.rate_idr,
               EXISTS (SELECT 1 FROM incident_approvals a WHERE a.incident_id=i.id AND a.user_id=%s) AS requester_approved,
               EXISTS (SELECT 1 FROM incident_approvals a WHERE a.incident_id=i.id AND a.user_id=%s) AS provider_approved
        FROM incidents i JOIN tasks t ON t.id=i.task_id
        JOIN orders o ON o.id=t.order_id JOIN reservations held ON held.id=t.reservation_id
        JOIN proposal_allocations a ON a.proposal_id=o.proposal_id AND a.slot_id=held.slot_id
        WHERE i.task_id=%s ORDER BY i.id
    """, (row["owner_id"], row["provider_id"], task_id)).fetchall()


@router.post("/incidents/{incident_id}/approve", dependencies=[Depends(csrf)])
def approve_incident(incident_id: int, user: CurrentUser, db: DB, payload: WaiverDecision | None = None):
    uid = user_id(db, user.username)
    row = db.execute("SELECT task_id FROM incidents WHERE id=%s", (incident_id,)).fetchone()
    if row is None:
        fail(404, "Incident not found")
    order, task = locked_task(db, row["task_id"])
    incident = db.execute("SELECT * FROM incidents WHERE id=%s FOR UPDATE", (incident_id,)).fetchone()
    if uid not in (order["owner_id"], task["provider_id"]):
        fail(403, "Not an incident participant")
    if incident["status"] != "open":
        fail(409, "Incident already resolved")
    # Older clients never saw the waiver. Their bodyless approval is safe only without one.
    if incident["waive_cost"] != (payload.waive_cost if payload else False):
        fail(409, "Periksa dan setujui ketentuan biaya porsi yang dilepas.")
    db.execute("INSERT INTO incident_approvals(incident_id,user_id) VALUES (%s,%s) ON CONFLICT DO NOTHING", (incident_id, uid))
    return {"id": incident_id, "status": "open"}


@router.post("/incidents/{incident_id}/resolve", dependencies=[Depends(csrf)])
def resolve_incident(incident_id: int, user: CurrentUser, db: DB):
    uid = user_id(db, user.username)
    row = db.execute("SELECT task_id FROM incidents WHERE id=%s", (incident_id,)).fetchone()
    if row is None:
        fail(404, "Incident not found")
    order, task = locked_task(db, row["task_id"])
    incident = db.execute("SELECT * FROM incidents WHERE id=%s FOR UPDATE", (incident_id,)).fetchone()
    if uid != order["owner_id"]:
        fail(403, "Only the requester may resolve")
    if incident["status"] != "open":
        fail(409, "Incident already resolved")
    approvals = {r["user_id"] for r in db.execute("SELECT user_id FROM incident_approvals WHERE incident_id=%s", (incident_id,)).fetchall()}
    if not {order["owner_id"], task["provider_id"]} <= approvals:
        fail(409, "Both participants must approve the resolution")
    reservation = db.execute("SELECT * FROM reservations WHERE id=%s FOR UPDATE", (task["reservation_id"],)).fetchone()
    released = task["quantity"] - incident["completed_quantity"]
    if released:
        lock_recovery_family(db, order["request_id"])
    _release_capacity(db, reservation["slot_id"], released)
    db.execute("UPDATE reservations SET released=released+%s WHERE id=%s", (released, reservation["id"]))
    # Completed work remains available for the requester to accept; zero work is cancelled.
    state = 'submitted' if incident["completed_quantity"] else 'cancelled'
    db.execute("""
        UPDATE tasks SET status=%s, quantity=%s, submitted_at=CASE
            WHEN %s='cancelled' THEN NULL
            WHEN status='submitted' THEN submitted_at
            ELSE clock_timestamp() END
        WHERE id=%s
    """, (state, incident["completed_quantity"] or task["quantity"], state, task["id"]))
    db.execute("UPDATE incidents SET status='resolved', released_quantity=%s WHERE id=%s", (released, incident_id))
    finish_order_if_complete(db, order["id"])
    return order_view(db, order["id"], uid)
