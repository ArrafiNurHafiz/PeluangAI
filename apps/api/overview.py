"""Account-scoped, current actions and accepted work. Never treat a quote as revenue."""
from datetime import datetime
from typing import Literal

from fastapi import APIRouter, Response
from pydantic import BaseModel

from main import DB, CurrentUser
from planning import PROPOSAL_STATUS, user_id

router = APIRouter(prefix='/api/v1', tags=['overview'])


class Alert(BaseModel):
    kind: Literal['incident', 'recover', 'inspect', 'revise', 'due', 'overdue', 'offer', 'decide', 'confirm', 'deadline']
    id: int
    due: datetime


class Impact(BaseModel):
    role: Literal['buyer', 'supplier']
    unit: str
    quantity: int
    recovered: int
    value_idr: int
    providers: int
    timed: int
    on_time: int


class Overview(BaseModel):
    alerts: list[Alert]
    impact: list[Impact]


# Exclude stale versions using the same eligibility predicate as confirmation.
# Only surface the most urgent action per order, even when several tasks are late.
ALERTS = f"""
WITH active AS MATERIALIZED (
    SELECT p.id, r.id AS rid, r.owner_id=%(uid)s AS buyer, least(p.expires_at, r.deadline) AS due,
           p.shortage=0 AND p.total_idr<=r.budget_idr AS fits,
           EXISTS (SELECT FROM proposal_allocations a WHERE a.proposal_id=p.id AND a.profile_rate_idr IS NOT NULL) AS offer
    FROM proposals p JOIN requests r ON r.id=p.request_id
    WHERE p.status='active' AND (r.owner_id=%(uid)s OR EXISTS (
        SELECT FROM proposal_allocations a WHERE a.proposal_id=p.id AND a.provider_id=%(uid)s))
      AND ({PROPOSAL_STATUS})='active'
), actions AS (
    SELECT CASE WHEN NOT EXISTS (SELECT FROM proposal_decisions d WHERE d.proposal_id=p.id AND d.user_id=%(uid)s)
            THEN CASE WHEN buyer AND offer THEN 'offer' ELSE 'decide' END
        WHEN buyer AND fits AND NOT EXISTS (
            SELECT FROM proposal_allocations a WHERE a.proposal_id=p.id AND NOT EXISTS (
                SELECT FROM proposal_decisions d WHERE d.proposal_id=p.id AND d.user_id=a.provider_id AND d.approved))
            THEN 'confirm' END AS kind, id, due FROM active p
    UNION ALL
    SELECT 'deadline', r.id, r.deadline FROM requests r
    WHERE r.owner_id=%(uid)s AND r.status='published' AND r.deadline>now()
      AND r.deadline<=now()+interval '24 hours' AND NOT EXISTS (SELECT FROM active WHERE rid=r.id)
    UNION ALL
    SELECT CASE
        WHEN EXISTS (SELECT FROM incidents i WHERE i.task_id=t.id AND i.status='open') THEN 'incident'
        WHEN o.owner_id=%(uid)s AND EXISTS (SELECT FROM incidents i WHERE i.task_id=t.id AND i.status='resolved'
            AND i.released_quantity>0 AND NOT EXISTS (SELECT FROM requests child WHERE child.recovery_incident_id=i.id))
            AND lower(r.category) IN ('katering','food','makanan','catering')
            AND lower(r.unit) NOT IN ('hari','sesi') AND r.starts_at>now() THEN 'recover'
        WHEN t.status='submitted' AND o.owner_id=%(uid)s THEN 'inspect'
        WHEN t.status='revision' AND t.provider_id=%(uid)s THEN 'revise'
        WHEN t.status IN ('assigned','revision') AND r.ends_at<=now() THEN 'overdue'
        WHEN t.status IN ('assigned','revision') AND r.ends_at<=now()+interval '2 hours' THEN 'due'
        END, o.id, r.ends_at
    FROM tasks t JOIN orders o ON o.id=t.order_id JOIN requests r ON r.id=o.request_id
    WHERE (o.owner_id=%(uid)s OR t.provider_id=%(uid)s) AND o.status='active'
), ranked AS (
    SELECT DISTINCT ON (kind IN ('incident','recover','inspect','revise','overdue','due'), id, kind='deadline')
        kind,id,due,array_position(ARRAY['incident','recover','overdue','revise','inspect','due'],kind) AS priority
    FROM actions WHERE kind IS NOT NULL
    ORDER BY kind IN ('incident','recover','inspect','revise','overdue','due'), id, kind='deadline', priority
)
SELECT kind,id,due FROM ranked ORDER BY priority<=3 DESC NULLS LAST, due, id, kind
"""


@router.get('/overview', responses={401: {'description': 'Authentication required'}})
def overview(user: CurrentUser, db: DB, response: Response) -> Overview:
    response.headers['Cache-Control'] = 'private, no-store'
    params = {'uid': user_id(db, user.username)}
    alerts = db.execute(ALERTS, params).fetchall()
    impact = db.execute("""
        SELECT CASE WHEN o.owner_id=%(uid)s THEN 'buyer' ELSE 'supplier' END AS role, lower(r.unit) AS unit,
               sum(t.quantity) AS quantity, sum(t.quantity * a.rate_idr) AS value_idr,
               count(DISTINCT t.provider_id) AS providers,
               coalesce(sum(t.quantity) FILTER (WHERE r.recovery_incident_id IS NOT NULL),0) AS recovered,
               coalesce(sum(t.quantity) FILTER (WHERE t.submitted_at IS NOT NULL),0) AS timed,
               coalesce(sum(t.quantity) FILTER (WHERE t.submitted_at<=r.ends_at),0) AS on_time
        FROM tasks t JOIN orders o ON o.id=t.order_id JOIN requests r ON r.id=o.request_id
        JOIN reservations b ON b.id=t.reservation_id
        JOIN proposal_allocations a ON a.proposal_id=o.proposal_id AND a.slot_id=b.slot_id
        WHERE t.status='accepted' AND (o.owner_id=%(uid)s OR t.provider_id=%(uid)s)
        GROUP BY 1,2 ORDER BY 1,2
    """, params).fetchall()
    return Overview(alerts=alerts, impact=impact)
