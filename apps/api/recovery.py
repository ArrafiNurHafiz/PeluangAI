"""Read-only kitchen loss estimates and incident-bound replacement requests."""
from typing import Annotated

from fastapi import APIRouter, Depends, HTTPException, Path
from pydantic import BaseModel, ConfigDict, Field

from main import DB, CurrentUser, csrf

router = APIRouter(prefix='/api/v1', tags=['recovery'])
ResourceId = Annotated[int, Path(gt=0, le=2**63 - 1)]


class WaiverDecision(BaseModel):
    model_config = ConfigDict(extra='forbid')
    waive_cost: bool = Field(default=False, strict=True)


class PublishRecovery(BaseModel):
    # Neither quantity nor any other term is negotiable in this operation.
    model_config = ConfigDict(extra='forbid')


class Alternative(BaseModel):
    asset_id: int
    slot_id: int
    capacity: int
    rate_idr: int
    interested: bool
    quantity: int


class RecoveryPreview(BaseModel):
    simulation: bool
    task_id: int
    incident_id: int | None
    order_id: int
    root_request_id: int
    recovery_request_id: int | None
    recovery_order_id: int | None
    unit: str
    retained_quantity: int
    released_quantity: int
    old_cost_idr: int
    waived_idr: int
    incident_waived_idr: int
    budget_idr: int
    remaining_idr: int
    estimated_idr: int
    change_idr: int
    balance_idr: int
    shortage: int
    willing_shortage: int
    candidates: list[Alternative]
    can_publish: bool
    delivery_possible: bool


# Shared by opportunity discovery, new interest, planning and locked validation.
# Reject the physical kitchen across all slots and authorized accounts.
RECOVERY_ELIGIBLE = """
    (r.recovery_root_id IS NULL OR NOT EXISTS (
        SELECT 1 FROM requests member JOIN orders booked ON booked.request_id=member.id
        JOIN reservations held ON held.order_id=booked.id
        JOIN proposal_allocations signed ON signed.proposal_id=booked.proposal_id AND signed.slot_id=held.slot_id
        WHERE (member.id=r.recovery_root_id OR member.recovery_root_id=r.recovery_root_id)
          AND held.released > 0 AND signed.asset_id=s.asset_id
    ))
"""


def catering(category: str, unit: str) -> bool:
    return category.lower() in ('katering', 'catering', 'makanan', 'food') and unit.lower() not in ('hari', 'sesi')


def lock_recovery_family(db, request_id: int):
    # Take this before asset locks in both release and confirmation paths.
    db.execute("""
        SELECT root.id FROM requests member
        JOIN requests root ON root.id=COALESCE(member.recovery_root_id,member.id)
        WHERE member.id=%s FOR NO KEY UPDATE OF root
    """, (request_id,)).fetchone()


def _family(db, root_id: int, lost_asset: int | None = None):
    # The signed rate (including negotiated discounts) is immutable. Only the
    # specific releases agreed free of charge reduce the family's liability.
    row = db.execute("""
        SELECT root.quantity,root.budget_idr,
               sum(held.quantity-held.released) AS retained_quantity,
               COALESCE(sum(held.quantity-held.released) FILTER (
                   WHERE a.asset_id=%s AND t.status<>'accepted'
               ),0) AS at_risk_quantity,
               sum(held.quantity*a.rate_idr)::bigint AS old_cost_idr,
               sum(a.rate_idr * COALESCE((
                   SELECT sum(i.released_quantity) FROM incidents i
                   WHERE i.task_id=t.id AND i.status='resolved' AND i.waive_cost
               ),0))::bigint AS waived_idr
        FROM requests root JOIN requests member ON member.id=root.id OR member.recovery_root_id=root.id
        JOIN orders o ON o.request_id=member.id
        JOIN reservations held ON held.order_id=o.id
        JOIN tasks t ON t.reservation_id=held.id
        JOIN proposal_allocations a ON a.proposal_id=o.proposal_id AND a.slot_id=held.slot_id
        WHERE root.id=%s GROUP BY root.id
    """, (lost_asset, root_id)).fetchone()
    row['remaining_idr'] = row['budget_idr'] - row['old_cost_idr'] + row['waived_idr']
    return row


def check_recovery(db, request, total_idr: int):
    """Re-read after the family lock, not from the proposal's budget snapshot."""
    valid = db.execute("""
        SELECT 1 FROM requests child JOIN incidents i ON i.id=child.recovery_incident_id
        JOIN tasks t ON t.id=i.task_id JOIN orders o ON o.id=t.order_id
        JOIN requests source ON source.id=o.request_id
        WHERE child.id=%s AND i.status='resolved' AND i.released_quantity=child.quantity
          AND child.recovery_root_id=COALESCE(source.recovery_root_id,source.id)
          AND (child.owner_id,child.category,child.region,child.specification,child.unit,
               child.starts_at,child.ends_at,child.splittable,child.quality_standard)
              IS NOT DISTINCT FROM
              (source.owner_id,source.category,source.region,source.specification,source.unit,
               source.starts_at,source.ends_at,source.splittable,source.quality_standard)
    """, (request['id'],)).fetchone()
    if not valid:
        raise HTTPException(409, 'Syarat pemulihan tidak sesuai dengan insiden.')
    family = _family(db, request['recovery_root_id'])
    if request['quantity'] > family['quantity'] - family['retained_quantity']:
        raise HTTPException(409, 'Jumlah pengganti melebihi porsi yang masih kurang.')
    if total_idr > family['remaining_idr']:
        raise HTTPException(409, 'Biaya pengganti melebihi sisa anggaran pesanan. Perbarui data.')


def _source(db, username, *, task_id=None, incident_id=None):
    if (task_id is None) == (incident_id is None):
        raise HTTPException(422, 'Pilih satu tugas atau satu insiden.')
    row = db.execute("""
        SELECT t.id AS task_id,t.status,t.order_id,owner.username,r.id AS source_id,
               COALESCE(r.recovery_root_id,r.id) AS root_request_id,r.category,r.unit,r.splittable,
               r.starts_at > clock_timestamp() AS delivery_possible,
               a.asset_id,a.rate_idr,held.quantity-held.released AS held_quantity,
               i.id AS incident_id,i.status AS incident_status,i.released_quantity,i.waive_cost,
               child.id AS recovery_request_id,replacement.id AS recovery_order_id,p.total_idr AS confirmed_idr
        FROM tasks t JOIN orders o ON o.id=t.order_id JOIN users owner ON owner.id=o.owner_id
        JOIN requests r ON r.id=o.request_id JOIN reservations held ON held.id=t.reservation_id
        JOIN proposal_allocations a ON a.proposal_id=o.proposal_id AND a.slot_id=held.slot_id
        LEFT JOIN incidents i ON i.task_id=t.id AND i.id=%s
        LEFT JOIN requests child ON child.recovery_incident_id=i.id
        LEFT JOIN orders replacement ON replacement.request_id=child.id
        LEFT JOIN proposals p ON p.id=replacement.proposal_id
        WHERE t.id=%s OR i.id=%s
    """, (incident_id, task_id, incident_id)).fetchone()
    if not row:
        raise HTTPException(404, 'Tugas atau insiden tidak ditemukan.')
    if row['username'] != username:
        raise HTTPException(403, 'Hanya pemesan yang dapat meninjau pemulihan.')
    if not catering(row['category'], row['unit']):
        raise HTTPException(409, 'Pemulihan ini khusus pesanan katering.')
    if task_id is not None:
        if row['status'] in ('accepted', 'cancelled') or not row['held_quantity']:
            raise HTTPException(409, 'Tugas ini sudah selesai atau dibatalkan.')
    elif row['incident_status'] != 'resolved' or not row['released_quantity']:
        raise HTTPException(409, 'Tutup insiden dengan porsi yang dilepas sebelum mencari pengganti.')
    return row


def _alternatives(db, source):
    # requests_api imports RECOVERY_ELIGIBLE. Use its full matching rules on
    # a hypothetical published request, without creating interests or plans.
    from requests_api import AVAILABLE, MATCH_TERMS

    return db.execute(f"""
        WITH demand AS (
            SELECT owner_id,category,region,specification,unit,starts_at,ends_at,
                   'published' AS status,COALESCE(recovery_root_id,id) AS recovery_root_id
            FROM requests WHERE id=%s
        )
        SELECT * FROM (
            SELECT DISTINCT ON (a.id) a.id AS asset_id,s.id AS slot_id,
                   s.capacity-s.reserved AS capacity,p.rate_idr,
                   EXISTS (SELECT 1 FROM interests i WHERE i.request_id=%s
                       AND i.user_id=p.user_id AND i.slot_id=s.id) AS interested
            FROM demand r JOIN profiles p ON p.user_id<>r.owner_id
            JOIN asset_access aa ON aa.asset_id=p.asset_id AND aa.user_id=p.user_id
            JOIN assets a ON a.id=p.asset_id JOIN slots s ON s.asset_id=a.id
            WHERE a.id<>%s AND {MATCH_TERMS} AND {AVAILABLE}
            ORDER BY a.id, interested DESC, p.rate_idr, s.id, p.user_id, p.id
        ) alternatives ORDER BY rate_idr,slot_id
    """, (source['source_id'], source['recovery_request_id'], source['asset_id'])).fetchall()


def recovery_preview(db, username: str, *, task_id: int | None = None, incident_id: int | None = None) -> dict:
    from planning import allocate_offers

    source = _source(db, username, task_id=task_id, incident_id=incident_id)
    simulation = task_id is not None
    # One healthy kitchen can hold its original part and later replacements.
    family = _family(db, source['root_request_id'], source['asset_id'] if simulation else None)
    quantity = family['at_risk_quantity'] if simulation else source['released_quantity']
    retained = family['retained_quantity'] - family['at_risk_quantity']
    waived = quantity * source['rate_idr'] if source['waive_cost'] else 0
    confirmed = source['recovery_order_id'] is not None
    alternatives = []
    if confirmed:
        estimate = source['confirmed_idr']
        shortage = willing_shortage = 0
    else:
        if source['delivery_possible']:
            alternatives = _alternatives(db, source)
        for candidate in alternatives:
            candidate['quantity'] = 0
        chosen, shortage = allocate_offers(quantity, source['splittable'], alternatives)
        for candidate, amount in chosen:
            candidate['quantity'] = amount
        estimate = sum(c['rate_idr'] * amount for c, amount in chosen)
        willing = [c for c in alternatives if c['interested']]
        _, willing_shortage = allocate_offers(quantity, source['splittable'], willing)
    return {
        **{key: source[key] for key in ('task_id', 'incident_id', 'order_id', 'root_request_id', 'unit',
                                       'recovery_request_id', 'recovery_order_id', 'delivery_possible')},
        'simulation': simulation, 'retained_quantity': retained, 'released_quantity': quantity,
        'old_cost_idr': family['old_cost_idr'] - (estimate if confirmed else 0),
        'budget_idr': family['budget_idr'], 'remaining_idr': family['remaining_idr'],
        'waived_idr': family['waived_idr'], 'incident_waived_idr': waived,
        'estimated_idr': estimate, 'change_idr': estimate - waived,
        'balance_idr': family['remaining_idr'] - (0 if confirmed else estimate),
        'shortage': shortage, 'willing_shortage': willing_shortage, 'candidates': alternatives,
        'can_publish': not simulation and source['recovery_request_id'] is None and source['delivery_possible']
                       and quantity <= family['quantity'] - retained,
    }


@router.get('/tasks/{task_id}/recovery', response_model=RecoveryPreview)
def simulate_loss(task_id: ResourceId, user: CurrentUser, db: DB):
    return recovery_preview(db, user.username, task_id=task_id)


@router.get('/incidents/{incident_id}/recovery', response_model=RecoveryPreview)
def preview_recovery(incident_id: ResourceId, user: CurrentUser, db: DB):
    return recovery_preview(db, user.username, incident_id=incident_id)


@router.post('/incidents/{incident_id}/recovery', dependencies=[Depends(csrf)], status_code=201)
def publish_recovery(incident_id: ResourceId, user: CurrentUser, db: DB,
                     payload: PublishRecovery | None = None) -> dict[str, int]:
    source = _source(db, user.username, incident_id=incident_id)
    if source['recovery_request_id'] is not None:
        raise HTTPException(409, 'Pemulihan sudah diterbitkan. Perbarui data.')
    root_id = source['root_request_id']
    lock_recovery_family(db, root_id)
    family = _family(db, root_id)
    if source['released_quantity'] > family['quantity'] - family['retained_quantity']:
        raise HTTPException(409, 'Porsi yang masih kurang sudah berubah. Perbarui data.')
    # A new approval window can run until the original start, never beyond it.
    linked = db.execute("""
        INSERT INTO requests(owner_id,category,region,specification,unit,quantity,budget_idr,
                             starts_at,ends_at,deadline,splittable,quality_standard,status,
                             recovery_incident_id,recovery_root_id)
        SELECT owner_id,category,region,specification,unit,%s,%s,starts_at,ends_at,starts_at,
               splittable,quality_standard,'published',%s,%s
        FROM requests WHERE id=%s AND starts_at>clock_timestamp()
        ON CONFLICT (recovery_incident_id) DO NOTHING RETURNING id AS request_id
    """, (source['released_quantity'], family['remaining_idr'], incident_id, root_id, source['source_id'])).fetchone()
    if not linked:
        raise HTTPException(409, 'Pemulihan sudah diterbitkan atau waktu mulai sudah lewat. Perbarui data.')
    return linked
