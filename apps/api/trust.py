"""Public business cards, manual verification and transaction-bound feedback."""
from datetime import datetime
from typing import Annotated

from fastapi import APIRouter, Depends, Path, Request
from pydantic import BaseModel, ConfigDict, Field

from main import DB, DEMO_PREFIX, SESSION_COOKIE, CurrentUser, csrf
from planning import fail, locked_task, user_id
from profiles import admin_only

router = APIRouter(prefix="/api/v1", tags=["businesses and reviews"], responses={
    401: {"description": "Sesi tidak berlaku"},
    403: {"description": "Akses atau asal permintaan tidak diizinkan"},
    404: {"description": "Usaha atau tugas tidak tersedia"},
    409: {"description": "Versi usaha berubah atau tugas tidak dapat diulas"},
})
ResourceId = Annotated[int, Path(gt=0, le=2**63 - 1)]


class BusinessInput(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    name: str = Field(min_length=1, max_length=120, pattern=r"^[^\x00-\x1f\x7f]*$")
    portfolio: str = Field(default="", max_length=2000, pattern=r"^[^\x00]*$")
    version: int = Field(strict=True, ge=0, le=2**63 - 1, description="0 untuk usaha baru")


class Verification(BaseModel):
    model_config = ConfigDict(extra="forbid")
    verified: bool = Field(strict=True)
    version: int = Field(strict=True, gt=0, le=2**63 - 1)


class Review(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    rating: int = Field(strict=True, ge=1, le=5)
    comment: str = Field(default="", max_length=600, pattern=r"^[^\x00]*$",
                         description="Hanya untuk pemesan dan penyedia bagian ini")


class BusinessSummary(BaseModel):
    provider_id: int
    name: str
    verified: bool


class BusinessDetail(BaseModel):
    provider_id: int
    is_self: bool
    name: str | None
    portfolio: str
    version: int
    verified: bool
    checked_at: datetime | None
    accepted_count: int
    cancelled_count: int
    timed_count: int
    on_time_count: int
    review_count: int
    average_rating: float | None


@router.get("/businesses")
def list_businesses(user: CurrentUser, db: DB) -> list[BusinessSummary]:
    return db.execute("""
        SELECT b.provider_id, b.name, b.verified FROM businesses b
        WHERE EXISTS (SELECT 1 FROM asset_access a WHERE a.user_id=b.provider_id)
        ORDER BY lower(b.name), b.provider_id
    """).fetchall()


def _business(db, provider_id, viewer_id):
    # Only a proposal's buyer may see history for a provider without a public card.
    card = db.execute("""
        SELECT u.id AS provider_id, u.id=%(viewer)s AS is_self, b.name, coalesce(b.portfolio,'') AS portfolio,
               coalesce(b.version,0) AS version, coalesce(b.verified,false) AS verified, b.checked_at
        FROM users u LEFT JOIN businesses b ON b.provider_id=u.id AND (
            u.id=%(viewer)s OR EXISTS (SELECT 1 FROM asset_access WHERE user_id=u.id))
        WHERE u.id=%(provider)s AND (u.id=%(viewer)s OR b.provider_id IS NOT NULL OR EXISTS (
            SELECT 1 FROM requests r JOIN proposals p ON p.request_id=r.id
            JOIN proposal_allocations pa ON pa.proposal_id=p.id
            WHERE r.owner_id=%(viewer)s AND pa.provider_id=u.id
        ))
    """, {"viewer": viewer_id, "provider": provider_id}).fetchone()
    if not card:
        fail(404, "Profil usaha tidak tersedia.")
    # A buyer's inspection time is not the provider's delivery time. Legacy tasks
    # without an actual submission count toward outcomes, not punctuality.
    stats = db.execute("""
        SELECT count(*) FILTER (WHERE t.status='accepted') AS accepted_count,
               count(*) FILTER (WHERE t.status='cancelled') AS cancelled_count,
               count(t.submitted_at) FILTER (WHERE t.status='accepted' AND p.request_snapshot->>'ends_at' IS NOT NULL) AS timed_count,
               count(*) FILTER (WHERE t.status='accepted' AND t.submitted_at <= (p.request_snapshot->>'ends_at')::timestamptz) AS on_time_count,
               count(tr.rating) AS review_count, round(avg(tr.rating), 2) AS average_rating
        FROM tasks t JOIN orders o ON o.id=t.order_id JOIN proposals p ON p.id=o.proposal_id
        LEFT JOIN task_reviews tr ON tr.task_id=t.id AND t.status='accepted'
        WHERE t.provider_id=%s AND t.status IN ('accepted','cancelled')
          AND lower(p.request_snapshot->>'unit') <> 'hari'
    """, (provider_id,)).fetchone()
    return {**card, **stats}


@router.get("/businesses/me")
def my_business(user: CurrentUser, db: DB) -> BusinessDetail:
    uid = user_id(db, user.username)
    return _business(db, uid, uid)


@router.get("/businesses/{provider_id}")
def view_business(provider_id: ResourceId, user: CurrentUser, db: DB) -> BusinessDetail:
    return _business(db, provider_id, user_id(db, user.username))


def _lock_grant(db, provider_id):
    if not db.execute("SELECT 1 FROM asset_access WHERE user_id=%s LIMIT 1 FOR KEY SHARE", (provider_id,)).fetchone():
        fail(403, "Usaha harus memiliki akses aset yang aktif.")


def _check_version(row, version):
    if not row or row["version"] != version:
        fail(409, "Profil usaha berubah. Perbarui data dan tinjau kembali sebelum menyimpan.")


@router.put("/businesses/me", dependencies=[Depends(csrf)])
def publish_business(payload: BusinessInput, user: CurrentUser, db: DB) -> BusinessDetail:
    uid = user_id(db, user.username)
    _lock_grant(db, uid)
    if payload.version == 0:
        created = db.execute("""
            INSERT INTO businesses(provider_id,name,portfolio) VALUES (%s,%s,%s)
            ON CONFLICT (provider_id) DO NOTHING RETURNING version
        """, (uid, payload.name, payload.portfolio)).fetchone()
        if not created:
            fail(409, "Profil usaha sudah dibuat. Perbarui data sebelum mengubahnya.")
    else:
        row = db.execute("SELECT name,portfolio,version FROM businesses WHERE provider_id=%s FOR UPDATE", (uid,)).fetchone()
        _check_version(row, payload.version)
        if (row["name"], row["portfolio"]) != (payload.name, payload.portfolio):
            db.execute("""
                UPDATE businesses SET name=%s, portfolio=%s, version=version+1,
                       verified=false, checked_by=NULL, checked_at=NULL WHERE provider_id=%s
            """, (payload.name, payload.portfolio, uid))
    return _business(db, uid, uid)


@router.put("/admin/businesses/{provider_id}/verification", dependencies=[Depends(csrf)])
def verify_business(provider_id: ResourceId, payload: Verification, request: Request,
                    user: CurrentUser, db: DB) -> BusinessDetail:
    admin_only(user)
    uid = user_id(db, user.username)
    if request.cookies[SESSION_COOKIE].startswith(DEMO_PREFIX) or uid == provider_id:
        fail(403, "Verifikasi harus dilakukan oleh administrator lain di luar demo.")
    _lock_grant(db, provider_id)
    row = db.execute("SELECT version FROM businesses WHERE provider_id=%s FOR UPDATE", (provider_id,)).fetchone()
    if not row:
        fail(404, "Penyedia belum menerbitkan profil usaha.")
    _check_version(row, payload.version)
    db.execute("""
        UPDATE businesses SET verified=%s, checked_by=%s, checked_at=clock_timestamp(), version=version+1
        WHERE provider_id=%s
    """, (payload.verified, uid, provider_id))
    return _business(db, provider_id, uid)


@router.post("/tasks/{task_id}/review", dependencies=[Depends(csrf)], status_code=201)
def review_task(task_id: ResourceId, payload: Review, user: CurrentUser, db: DB) -> Review:
    uid = user_id(db, user.username)
    order, task = locked_task(db, task_id)
    if uid != order["owner_id"] or uid == task["provider_id"]:
        fail(403, "Hanya pemesan yang boleh mengulas hasil.")
    if task["status"] != "accepted":
        fail(409, "Hanya bagian yang sudah diterima yang dapat diulas.")
    if db.execute("SELECT 1 FROM proposals WHERE id=%s AND lower(request_snapshot->>'unit')='hari'",
                  (order["proposal_id"],)).fetchone():
        fail(409, "Ulasan tidak tersedia untuk sewa.")
    review = db.execute("""
        INSERT INTO task_reviews(task_id,reviewer_id,rating,comment) VALUES (%s,%s,%s,%s)
        ON CONFLICT (task_id) DO NOTHING RETURNING rating,comment
    """, (task_id, uid, payload.rating, payload.comment)).fetchone()
    if not review:
        fail(409, "Bagian ini sudah diulas. Perbarui pesanan untuk melihat ulasannya.")
    return review
