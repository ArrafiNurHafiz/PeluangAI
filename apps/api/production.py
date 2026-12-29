"""Kitchen checkpoints share the order/task lock with incidents and handoff."""
from enum import StrEnum

from fastapi import APIRouter, Depends
from pydantic import BaseModel, ConfigDict

from main import DB, CurrentUser, csrf
from planning import fail, locked_task, order_view, user_id

router = APIRouter(prefix="/api/v1", tags=["production"])


class Stage(StrEnum):
    INGREDIENTS = "ingredients"
    COOKING = "cooking"
    PACKING = "packing"
    READY = "ready"
    IN_TRANSIT = "in_transit"


PREVIOUS_STAGE = dict(zip(Stage, ("pending", *Stage)))


class Checkpoint(BaseModel):
    model_config = ConfigDict(extra="forbid")
    stage: Stage


@router.post("/tasks/{task_id}/progress", dependencies=[Depends(csrf)], status_code=201)
def record_progress(task_id: int, payload: Checkpoint, user: CurrentUser, db: DB) -> dict:
    uid = user_id(db, user.username)
    order, task = locked_task(db, task_id)
    if task["provider_id"] != uid:
        fail(403, "Hanya penyedia tugas ini yang dapat melaporkan progres.")
    if task["status"] not in ("assigned", "revision") or PREVIOUS_STAGE[payload.stage] != task["stage"]:
        fail(409, "Tahap tidak sesuai urutan atau tugas sudah diserahkan. Perbarui pesanan.")
    restrictions = db.execute("""
        SELECT lower(request_snapshot->>'unit')='hari' AS rental,
               EXISTS (SELECT 1 FROM incidents WHERE task_id=%s AND status='open') AS incident
        FROM proposals WHERE id=%s
    """, (task_id, order["proposal_id"])).fetchone()
    if restrictions["rental"]:
        fail(409, "Tahap produksi tidak berlaku untuk sewa.")
    if restrictions["incident"]:
        fail(409, "Resolve the open incident first")
    db.execute("INSERT INTO task_progress(task_id, stage) VALUES (%s, %s)", (task_id, payload.stage.value))
    db.execute("UPDATE tasks SET stage=%s WHERE id=%s", (payload.stage.value, task_id))
    return order_view(db, order["id"], uid)
