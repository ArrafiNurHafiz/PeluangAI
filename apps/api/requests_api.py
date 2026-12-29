from datetime import UTC, datetime, timedelta
from typing import Annotated

from fastapi import APIRouter, Depends, HTTPException
from pydantic import (
    AwareDatetime,
    BaseModel,
    ConfigDict,
    Field,
    StringConstraints,
    field_validator,
    model_validator,
)

from main import DB, CurrentUser, csrf
from recovery import RECOVERY_ELIGIBLE

router = APIRouter(prefix="/api/v1", tags=["requests"])
Text = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=120)]
Unit = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)]
Specification = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=4000)]


def rental_too_long(unit: str | None, start: datetime | None, end: datetime | None) -> bool:
    return (unit is not None and unit.lower() == "hari" and start is not None and end is not None
            and end - start > timedelta(hours=24))


class RequestDraft(BaseModel):
    model_config = ConfigDict(extra="forbid")
    category: Text | None = None
    region: Text | None = None
    specification: Specification | None = None
    unit: Unit | None = None
    quantity: Annotated[int, Field(strict=True, ge=1, le=100000)] | None = None
    budget_idr: Annotated[int, Field(strict=True, ge=0, le=100000000000)] | None = None
    starts_at: AwareDatetime | None = None
    ends_at: AwareDatetime | None = None
    deadline: AwareDatetime | None = None
    splittable: Annotated[bool, Field(strict=True)] | None = None
    quality_standard: Specification | None = None

    @field_validator("category", "region", "specification", "unit", "quality_standard")
    @classmethod
    def no_nul(cls, value):
        if value is not None and "\x00" in value:
            raise ValueError("Teks tidak boleh mengandung karakter NUL")
        return value

    @model_validator(mode="after")
    def valid_interval(self):
        if self.starts_at and self.ends_at and self.starts_at >= self.ends_at:
            raise ValueError("Waktu awal harus sebelum waktu akhir")
        if rental_too_long(self.unit, self.starts_at, self.ends_at):
            raise ValueError("Durasi sewa maksimal 24 jam")
        if self.deadline and self.starts_at and self.deadline > self.starts_at:
            raise ValueError("Tenggat tidak boleh setelah waktu awal")
        return self


FIELDS = ("category", "region", "specification", "unit", "quantity", "budget_idr",
          "starts_at", "ends_at", "deadline", "splittable")
DRAFT_FIELDS = (*FIELDS, "quality_standard")
COLUMNS = ", ".join(("id", "owner_id", *DRAFT_FIELDS, "status", "recovery_incident_id"))


def request_view(row):
    return {**row, "missing": [name for name in FIELDS if row[name] is None]}


def locked_request(db, request_id, user):
    row = db.execute(f"SELECT {COLUMNS} FROM requests WHERE id = %s FOR UPDATE", (request_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Permintaan tidak ditemukan")
    return row


def require_owner(db, row, user):
    owner = db.execute("SELECT id FROM users WHERE username = %s", (user.username,)).fetchone()
    if owner is None or owner["id"] != row["owner_id"]:
        raise HTTPException(status_code=403, detail="Bukan pemilik permintaan")


def validate_publication(values):
    missing = [name for name in FIELDS if values[name] is None]
    if missing:
        raise HTTPException(status_code=422, detail={"missing": missing})
    if rental_too_long(values["unit"], values["starts_at"], values["ends_at"]):
        raise HTTPException(status_code=422, detail="Durasi sewa maksimal 24 jam")
    if values["deadline"] <= datetime.now(UTC):
        raise HTTPException(status_code=422, detail="Tenggat harus di masa depan")


@router.post("/requests", status_code=201, dependencies=[Depends(csrf)])
def create_request(payload: RequestDraft, user: CurrentUser, db: DB) -> dict:
    values = payload.model_dump()
    row = db.execute(
        f"INSERT INTO requests (owner_id, {', '.join(DRAFT_FIELDS)}) "
        f"SELECT id, {', '.join(['%s'] * len(DRAFT_FIELDS))} FROM users WHERE username = %s RETURNING {COLUMNS}",
        (*(values[name] for name in DRAFT_FIELDS), user.username),
    ).fetchone()
    return request_view(row)


@router.get("/requests")
def list_requests(user: CurrentUser, db: DB) -> list[dict]:
    rows = db.execute(
        f"SELECT {', '.join('r.' + c.strip() for c in COLUMNS.split(','))} FROM requests r "
        "JOIN users u ON u.id = r.owner_id WHERE u.username = %s ORDER BY r.id DESC", (user.username,),
    ).fetchall()
    return [request_view(row) for row in rows]


@router.get("/requests/{request_id}")
def get_request(request_id: int, user: CurrentUser, db: DB) -> dict:
    row = db.execute(f"SELECT {COLUMNS} FROM requests WHERE id = %s", (request_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Permintaan tidak ditemukan")
    require_owner(db, row, user)
    return request_view(row)


@router.put("/requests/{request_id}", dependencies=[Depends(csrf)])
def update_request(request_id: int, payload: RequestDraft, user: CurrentUser, db: DB) -> dict:
    row = locked_request(db, request_id, user)
    require_owner(db, row, user)
    if row["recovery_incident_id"] is not None:
        raise HTTPException(status_code=409, detail="Syarat penggantian mengikuti insiden yang disepakati.")
    if row["status"] not in ("draft", "published"):
        raise HTTPException(status_code=409, detail="Permintaan yang sudah dikonfirmasi tidak dapat diubah")
    values = payload.model_dump()
    # Clients predating standards omit the key. Only explicit null clears it.
    if "quality_standard" not in payload.model_fields_set:
        values["quality_standard"] = row["quality_standard"]
    if row["status"] == "published":
        validate_publication(values)
        if any(row[name] != values[name] for name in DRAFT_FIELDS):
            db.execute("UPDATE proposals SET status = 'invalid' WHERE request_id = %s AND status = 'active'", (request_id,))
    row = db.execute(
        f"UPDATE requests SET {', '.join(name + ' = %s' for name in DRAFT_FIELDS)} WHERE id = %s RETURNING {COLUMNS}",
        (*(values[name] for name in DRAFT_FIELDS), request_id),
    ).fetchone()
    return request_view(row)


@router.post("/requests/{request_id}/publish", dependencies=[Depends(csrf)])
def publish_request(request_id: int, user: CurrentUser, db: DB) -> dict:
    row = locked_request(db, request_id, user)
    require_owner(db, row, user)
    if row["status"] != "draft":
        raise HTTPException(status_code=409, detail="Permintaan sudah diterbitkan")
    validate_publication(row)
    row = db.execute(f"UPDATE requests SET status = 'published' WHERE id = %s RETURNING {COLUMNS}", (request_id,)).fetchone()
    return request_view(row)


# One slot covers the whole interval, including for each part of a split session.
MATCH_TERMS = rf"""
    r.status = 'published' AND p.rate_idr IS NOT NULL AND ({RECOVERY_ELIGIBLE})
    AND s.starts_at <= r.starts_at AND s.ends_at >= r.ends_at
    AND lower(p.category) = lower(r.category) AND lower(p.region) = lower(r.region)
    AND (
        (lower(p.specification) = lower(r.specification) AND lower(a.unit) = lower(r.unit))
        OR (
            lower(r.category) IN ('katering', 'catering', 'makanan', 'food')
            AND (lower(a.unit) = lower(r.unit)
                 OR (lower(a.unit) IN ('box', 'kotak') AND lower(r.unit) IN ('box', 'kotak')))
            AND regexp_replace(lower(p.specification), '^nasi[[:space:]]+(box|kotak)\M', 'nasi kotak')
              = regexp_replace(lower(r.specification), '^nasi[[:space:]]+(box|kotak)\M', 'nasi kotak')
        )
    )
"""

# Shared by discovery, agent tools, decisions and locked confirmation. A rental
# can outlast its slot, even when an incident released the unused quantity.
AVAILABLE = """
    s.capacity > s.reserved AND (lower(a.unit) <> 'hari' OR (
        s.capacity = 1 AND r.ends_at - r.starts_at <= interval '24 hours'
        AND NOT EXISTS (
            SELECT 1 FROM slots held JOIN reservations booking ON booking.slot_id = held.id
            WHERE held.asset_id = a.id AND booking.returned_at IS NULL
        )
    ))
"""

MATCH = f"""
    JOIN profiles p ON p.user_id = u.id
    JOIN asset_access aa ON aa.asset_id = p.asset_id AND aa.user_id = p.user_id
    JOIN assets a ON a.id = p.asset_id
    JOIN slots s ON s.asset_id = a.id
    WHERE u.username = %s AND r.owner_id <> u.id AND r.deadline > clock_timestamp() AND {MATCH_TERMS}
"""


@router.get("/opportunities")
def opportunities(user: CurrentUser, db: DB) -> dict:
    rows = db.execute("""
        SELECT DISTINCT r.id, r.category, r.region, r.specification, r.unit, r.quantity,
            r.budget_idr, r.starts_at, r.ends_at, r.deadline, r.splittable, r.quality_standard,
            p.id AS profile_id, a.id AS asset_id, a.name AS asset_name,
            s.id AS slot_id, s.starts_at AS slot_starts_at, s.ends_at AS slot_ends_at,
            s.capacity - s.reserved AS available, p.rate_idr,
            EXISTS (SELECT 1 FROM interests i WHERE i.request_id = r.id
                AND i.user_id = u.id AND i.slot_id = s.id) AS interested
        FROM requests r CROSS JOIN users u
    """ + MATCH + " AND " + AVAILABLE + " ORDER BY r.id, s.id, p.id", (user.username,)).fetchall()
    return {"items": [{**row, "source": "internal", "reason": "Kategori, wilayah, spesifikasi, satuan dan waktu cocok; kapasitas tersedia."} for row in rows],
            "empty_reason": None if rows else "Belum ada peluang cocok. Periksa profil, wilayah, spesifikasi, satuan dan slot Anda."}


def lock_asset_for_slot(db, slot_id):
    asset = db.execute("SELECT asset_id FROM slots WHERE id = %s", (slot_id,)).fetchone()
    if asset is None:
        raise HTTPException(status_code=404, detail="Slot tidak ditemukan")
    db.execute("SELECT id FROM assets WHERE id = %s FOR UPDATE", (asset["asset_id"],)).fetchone()
    db.execute("SELECT id FROM slots WHERE id = %s FOR UPDATE", (slot_id,)).fetchone()


@router.post("/requests/{request_id}/interests/{slot_id}", status_code=201, dependencies=[Depends(csrf)])
def express_interest(request_id: int, slot_id: int, user: CurrentUser, db: DB) -> dict:
    locked_request(db, request_id, user)
    lock_asset_for_slot(db, slot_id)
    match = db.execute(f"SELECT u.id, {AVAILABLE} AS available FROM requests r CROSS JOIN users u {MATCH}"
                       " AND r.id = %s AND s.id = %s LIMIT 1", (user.username, request_id, slot_id)).fetchone()
    if not match:
        raise HTTPException(status_code=403, detail="Anda tidak berhak menyatakan minat pada slot ini")
    if not match["available"]:
        raise HTTPException(status_code=409, detail="Kapasitas slot tidak tersedia")
    db.execute("INSERT INTO interests (request_id, user_id, slot_id) VALUES (%s, %s, %s) ON CONFLICT DO NOTHING",
               (request_id, match["id"], slot_id))
    return {"request_id": request_id, "slot_id": slot_id, "interested": True}


@router.delete("/requests/{request_id}/interests/{slot_id}", dependencies=[Depends(csrf)])
def withdraw_interest(request_id: int, slot_id: int, user: CurrentUser, db: DB) -> dict:
    row = locked_request(db, request_id, user)
    if row["status"] != "published":
        raise HTTPException(status_code=409, detail="Permintaan tidak lagi aktif")
    lock_asset_for_slot(db, slot_id)
    actor = db.execute("SELECT id FROM users WHERE username = %s", (user.username,)).fetchone()
    if actor["id"] == row["owner_id"]:
        raise HTTPException(status_code=403, detail="Pemesan tidak dapat menjadi penyedia")
    deleted = db.execute("DELETE FROM interests WHERE request_id = %s AND user_id = %s AND slot_id = %s RETURNING slot_id",
                         (request_id, actor["id"], slot_id)).fetchone()
    if deleted is None:
        raise HTTPException(status_code=403, detail="Tidak ada minat milik Anda pada slot ini")
    db.execute("UPDATE proposals SET status = 'invalid' WHERE request_id = %s AND status = 'active'", (request_id,))
    return {"request_id": request_id, "slot_id": slot_id, "interested": False}
