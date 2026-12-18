from datetime import UTC, datetime
from typing import Annotated

from fastapi import APIRouter, Depends, HTTPException
from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    StringConstraints,
    field_validator,
    model_validator,
)

from main import DB, CurrentUser, csrf

router = APIRouter(prefix="/api/v1", tags=["profiles and slots"])
Text = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=120)]
Specification = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=4000)]
Rate = Annotated[int, Field(strict=True, ge=0, le=100000000000)]
Capacity = Annotated[int, Field(strict=True, ge=1, le=100000)]


class ProfileFields(BaseModel):
    model_config = ConfigDict(extra="forbid")
    category: Text | None = None
    region: Text | None = None
    specification: Specification | None = None
    rate_idr: Rate | None = None

    @field_validator("category", "region", "specification")
    @classmethod
    def reject_nul(cls, value):
        if value is not None and "\x00" in value:
            raise ValueError("NUL is not allowed")
        return value


class ProfileCreate(ProfileFields):
    asset_id: int = Field(strict=True, gt=0)


class SlotInput(BaseModel):
    model_config = ConfigDict(extra="forbid")
    starts_at: datetime
    ends_at: datetime
    capacity: Capacity

    @field_validator("starts_at", "ends_at")
    @classmethod
    def utc_time(cls, value):
        if value.utcoffset() is None:
            raise ValueError("Timezone is required")
        return value.astimezone(UTC)

    @model_validator(mode="after")
    def valid_interval(self):
        if self.starts_at >= self.ends_at:
            raise ValueError("starts_at must be before ends_at")
        return self


class SlotCreate(SlotInput):
    asset_id: int = Field(strict=True, gt=0)


def lock_asset(db, asset_id):
    asset = db.execute("SELECT unit FROM assets WHERE id = %s FOR UPDATE", (asset_id,)).fetchone()
    if not asset:
        raise HTTPException(status_code=404, detail="Asset not found")
    return asset["unit"]


def require_access(db, asset_id, username):
    row = db.execute(
        "SELECT u.id FROM users u JOIN asset_access aa ON aa.user_id = u.id "
        "WHERE u.username = %s AND aa.asset_id = %s", (username, asset_id),
    ).fetchone()
    if not row:
        raise HTTPException(status_code=403, detail="Asset access required")
    return row["id"]


def admin_only(user):
    if not user.is_admin:
        raise HTTPException(status_code=403, detail="Admin required")


@router.get("/admin/users")
def list_users(user: CurrentUser, db: DB):
    admin_only(user)
    return db.execute("SELECT id, username FROM users ORDER BY username, id").fetchall()


@router.get("/asset-access")
def list_access(user: CurrentUser, db: DB):
    return db.execute(
        "SELECT aa.asset_id, aa.user_id FROM asset_access aa JOIN users u ON u.id = aa.user_id "
        "WHERE %s OR u.username = %s ORDER BY aa.asset_id, aa.user_id",
        (user.is_admin, user.username),
    ).fetchall()


@router.put("/assets/{asset_id}/access/{user_id}", dependencies=[Depends(csrf)])
def grant_access(asset_id: int, user_id: int, user: CurrentUser, db: DB):
    admin_only(user)
    lock_asset(db, asset_id)
    if not db.execute("SELECT id FROM users WHERE id = %s", (user_id,)).fetchone():
        raise HTTPException(status_code=404, detail="User not found")
    db.execute("INSERT INTO asset_access (asset_id, user_id) VALUES (%s, %s) ON CONFLICT DO NOTHING", (asset_id, user_id))
    return {"asset_id": asset_id, "user_id": user_id}


@router.delete("/assets/{asset_id}/access/{user_id}", dependencies=[Depends(csrf)], status_code=204)
def revoke_access(asset_id: int, user_id: int, user: CurrentUser, db: DB):
    admin_only(user)
    lock_asset(db, asset_id)
    db.execute("DELETE FROM asset_access WHERE asset_id = %s AND user_id = %s", (asset_id, user_id))


@router.get("/profiles")
def list_profiles(user: CurrentUser, db: DB):
    return db.execute(
        "SELECT p.*, a.unit FROM profiles p JOIN users u ON u.id = p.user_id "
        "JOIN assets a ON a.id = p.asset_id JOIN asset_access aa ON aa.asset_id = p.asset_id AND aa.user_id = p.user_id "
        "WHERE u.username = %s ORDER BY p.id", (user.username,),
    ).fetchall()


@router.post("/profiles", dependencies=[Depends(csrf)], status_code=201)
def create_profile(payload: ProfileCreate, user: CurrentUser, db: DB):
    unit = lock_asset(db, payload.asset_id)
    user_id = require_access(db, payload.asset_id, user.username)
    row = db.execute(
        "INSERT INTO profiles (user_id, asset_id, category, region, specification, rate_idr) "
        "VALUES (%s, %s, %s, %s, %s, %s) RETURNING *",
        (user_id, payload.asset_id, payload.category, payload.region, payload.specification, payload.rate_idr),
    ).fetchone()
    row["unit"] = unit
    return row


@router.patch("/profiles/{profile_id}", dependencies=[Depends(csrf)])
def edit_profile(profile_id: int, payload: ProfileFields, user: CurrentUser, db: DB):
    row = db.execute("SELECT asset_id FROM profiles WHERE id = %s", (profile_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail="Profile not found")
    unit = lock_asset(db, row["asset_id"])
    user_id = require_access(db, row["asset_id"], user.username)
    changes = payload.model_dump(exclude_unset=True)
    if changes:
        columns = ", ".join(f"{key} = %s" for key in changes)
        row = db.execute(
            f"UPDATE profiles SET {columns} WHERE id = %s AND user_id = %s RETURNING *",
            (*changes.values(), profile_id, user_id),
        ).fetchone()
    else:
        row = db.execute("SELECT * FROM profiles WHERE id = %s AND user_id = %s", (profile_id, user_id)).fetchone()
    if not row:
        raise HTTPException(status_code=403, detail="Profile owner required")
    row["unit"] = unit
    return row


@router.get("/slots")
def list_slots(asset_id: int, user: CurrentUser, db: DB):
    require_access(db, asset_id, user.username)
    return db.execute("SELECT * FROM slots WHERE asset_id = %s ORDER BY starts_at, id", (asset_id,)).fetchall()


def validate_slot(db, asset_id, unit, payload, slot_id=0):
    if unit.lower() == "hari" and payload.capacity != 1:
        raise HTTPException(status_code=422, detail="Kapasitas tiap aset sewa harus satu")
    if db.execute(
        "SELECT id FROM slots WHERE asset_id = %s AND id <> %s AND starts_at < %s AND ends_at > %s LIMIT 1",
        (asset_id, slot_id, payload.ends_at, payload.starts_at),
    ).fetchone():
        raise HTTPException(status_code=409, detail="Slot overlaps another slot")


@router.post("/slots", dependencies=[Depends(csrf)], status_code=201)
def create_slot(payload: SlotCreate, user: CurrentUser, db: DB):
    unit = lock_asset(db, payload.asset_id)
    require_access(db, payload.asset_id, user.username)
    validate_slot(db, payload.asset_id, unit, payload)
    return db.execute(
        "INSERT INTO slots (asset_id, starts_at, ends_at, capacity) VALUES (%s, %s, %s, %s) RETURNING *",
        (payload.asset_id, payload.starts_at, payload.ends_at, payload.capacity),
    ).fetchone()


@router.patch("/slots/{slot_id}", dependencies=[Depends(csrf)])
def edit_slot(slot_id: int, payload: SlotInput, user: CurrentUser, db: DB):
    row = db.execute("SELECT asset_id FROM slots WHERE id = %s", (slot_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail="Slot not found")
    unit = lock_asset(db, row["asset_id"])
    require_access(db, row["asset_id"], user.username)
    slot = db.execute("SELECT reserved FROM slots WHERE id = %s FOR UPDATE", (slot_id,)).fetchone()
    if slot["reserved"]:
        raise HTTPException(status_code=409, detail="Reserved slot cannot be changed")
    validate_slot(db, row["asset_id"], unit, payload, slot_id)
    if unit.lower() == "hari" and db.execute(
        "SELECT 1 FROM reservations WHERE slot_id=%s AND returned_at IS NULL LIMIT 1", (slot_id,)
    ).fetchone():
        raise HTTPException(status_code=409, detail="Pengembalian aset belum tercatat")
    return db.execute(
        "UPDATE slots SET starts_at = %s, ends_at = %s, capacity = %s WHERE id = %s RETURNING *",
        (payload.starts_at, payload.ends_at, payload.capacity, slot_id),
    ).fetchone()
