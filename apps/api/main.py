import hashlib
import os
import secrets
from datetime import UTC, datetime, timedelta
from typing import Annotated, Literal, get_args
from urllib.parse import urlsplit

import psycopg
from argon2 import PasswordHasher
from argon2.exceptions import InvalidHashError, VerificationError
from fastapi import Depends, FastAPI, Header, HTTPException, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.security import APIKeyCookie
from psycopg import sql
from psycopg.rows import dict_row
from psycopg.types.json import Jsonb
from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    SecretStr,
    StringConstraints,
    field_validator,
)

SESSION_COOKIE = "peluang_session"
SESSION_SECONDS = 8 * 60 * 60
DEMO_SCHEMA = "peluang_demo"
DEMO_PREFIX = "demo."
DEMO_SECONDS = 30 * 60
hasher = PasswordHasher()
# Equalize the expensive password verification path for unknown usernames.
DUMMY_HASH = hasher.hash(secrets.token_urlsafe(32))


def public_origin() -> str:
    origin = os.environ.get("PUBLIC_ORIGIN", "")
    parsed = urlsplit(origin)
    try:
        port = parsed.port
    except ValueError as exc:
        raise RuntimeError("Invalid PUBLIC_ORIGIN") from exc
    if (parsed.scheme not in ("https", "http") or not parsed.hostname
            or parsed.username is not None or parsed.password is not None
            or parsed.path or parsed.query or parsed.fragment
            or origin != f"{parsed.scheme}://{parsed.netloc}"
            or (parsed.scheme == "http" and parsed.hostname not in ("localhost", "127.0.0.1", "::1"))
            or (port is not None and not 1 <= port <= 65535)):
        raise RuntimeError("PUBLIC_ORIGIN must be an HTTPS origin (HTTP is allowed only on loopback)")
    return origin


def database():
    dsn = os.getenv("DATABASE_URL")
    if not dsn:
        raise HTTPException(status_code=503, detail="Service not ready")
    # Transaction poolers can assign the next transaction to a different backend.
    try:
        conn = psycopg.connect(dsn, row_factory=dict_row, connect_timeout=5, prepare_threshold=None)
    except psycopg.ProgrammingError:
        raise HTTPException(status_code=503, detail="Service not ready") from None
    with conn:
        conn.execute("SET LOCAL TIME ZONE 'UTC'")
        yield conn


# Close the transaction before returning success; a follow-up GET must see the write.
DB = Annotated[psycopg.Connection, Depends(database, scope="function")]
Username = Annotated[str, StringConstraints(pattern=r"^[A-Za-z0-9_.-]{3,64}$")]
CurrentPassword = Annotated[SecretStr, Field(min_length=1, max_length=1024)]
NewPassword = Annotated[SecretStr, Field(min_length=12, max_length=1024)]
TextName = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=120)]
TextUnit = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)]


class Login(BaseModel):
    model_config = ConfigDict(extra="forbid")
    username: Username
    password: CurrentPassword


DemoUsername = Literal["demo", "panitia", "dapur_melati", "dapur_sari", "dapur_rasa",
                       "dapur_nusa", "dapur_laras", "dapur_jaya"]


class GuestLogin(BaseModel):
    model_config = ConfigDict(extra="forbid")
    username: DemoUsername = "demo"


class UserCreate(BaseModel):
    model_config = ConfigDict(extra="forbid")
    username: Username
    password: NewPassword


class PasswordChange(BaseModel):
    model_config = ConfigDict(extra="forbid")
    current_password: CurrentPassword
    new_password: NewPassword


class User(BaseModel):
    username: str
    is_admin: bool


class AssetInput(BaseModel):
    model_config = ConfigDict(extra="forbid")
    name: TextName
    unit: TextUnit

    @field_validator("name", "unit")
    @classmethod
    def reject_nul(cls, value: str) -> str:
        if "\x00" in value:
            raise ValueError("NUL is not allowed")
        return value


class Asset(AssetInput):
    id: int


def csrf(
    origin: Annotated[str | None, Header(alias="Origin", description="Required: exact API origin")] = None,
    requested_with: Annotated[str | None, Header(alias="X-Requested-With", description="Required: XMLHttpRequest")] = None,
) -> None:
    try:
        expected = public_origin()
    except (RuntimeError, ValueError):
        raise HTTPException(status_code=503, detail="Service not ready") from None
    if origin != expected or requested_with != "XMLHttpRequest":
        raise HTTPException(status_code=403, detail="Invalid request origin")


def _use_demo_schema(db: DB) -> None:
    # Scope to this transaction only. Never fall back to real accounts or tables.
    db.execute(sql.SQL("SET LOCAL search_path TO {}").format(sql.Identifier(DEMO_SCHEMA)))
    if db.execute("SELECT to_regclass('sessions') AS sessions").fetchone()["sessions"] is None:
        raise HTTPException(status_code=503, detail="Demo not ready")


def current_user(
    db: DB, token: Annotated[str | None, Depends(APIKeyCookie(name=SESSION_COOKIE, auto_error=False))],
) -> User:
    if not token or not token.isascii() or len(token) > 128:
        raise HTTPException(status_code=401, detail="Authentication required")
    demo = token.startswith(DEMO_PREFIX)
    if demo:
        if os.getenv("PELUANG_DEMO") != "1":
            raise HTTPException(status_code=401, detail="Authentication required")
        _use_demo_schema(db)
    row = db.execute(
        "SELECT u.username, u.is_admin, u.password_hash = '!' AS guest FROM sessions s JOIN users u ON u.id = s.user_id "
        "WHERE s.token_hash = %s AND s.expires_at > now()",
        (hashlib.sha256(token.encode()).digest(),),
    ).fetchone()
    if row is None or (demo and (row["is_admin"] or not row["guest"] or row["username"] not in get_args(DemoUsername))):
        raise HTTPException(status_code=401, detail="Authentication required")
    return User(**row)


CurrentUser = Annotated[User, Depends(current_user)]
app = FastAPI(title="PeluangAI API", openapi_url="/api/v1/openapi.json", docs_url=None, redoc_url=None)


@app.exception_handler(psycopg.OperationalError)
async def database_error(request: Request, exc: psycopg.OperationalError):
    if isinstance(exc, (psycopg.errors.DeadlockDetected, psycopg.errors.SerializationFailure)):
        return JSONResponse(status_code=409, content={"detail": "Concurrent change; reload and retry"})
    return JSONResponse(status_code=503, content={"detail": "Service not ready"})


@app.exception_handler(RequestValidationError)
async def invalid_input(request: Request, exc: RequestValidationError):
    # FastAPI's default includes submitted values, including invalid passwords.
    errors = [{"loc": error["loc"], "type": error["type"], "msg": error["msg"]} for error in exc.errors()]
    return JSONResponse(status_code=422, content={"detail": errors})


@app.get("/api/v1/ready")
def readiness() -> dict[str, bool]:
    """Probe configuration and schema without disclosing database details."""
    try:
        public_origin()
        with psycopg.connect(os.environ["DATABASE_URL"], connect_timeout=3) as conn:
            conn.execute("SET LOCAL statement_timeout = '2s'")
            tables = ("users sessions login_limits assets asset_access profiles slots requests interests proposals "
                      "proposal_allocations proposal_decisions orders reservations tasks incidents incident_approvals "
                      "task_progress task_inspections businesses task_reviews")
            if not conn.execute("""
                SELECT EXISTS (SELECT 1 FROM users WHERE is_admin)
                    AND bool_and(to_regclass(name) IS NOT NULL)
                    AND (SELECT count(*) = 3 FROM pg_attribute WHERE attrelid=to_regclass('requests')
                         AND attname IN ('recovery_incident_id','recovery_root_id','quality_standard') AND NOT attisdropped)
                    AND EXISTS (SELECT 1 FROM pg_attribute
                                WHERE attrelid=to_regclass('reservations')
                                  AND attname='returned_at' AND NOT attisdropped)
                    AND (SELECT count(*) = 2 FROM pg_attribute
                         WHERE attrelid=to_regclass('proposal_allocations')
                           AND attname IN ('profile_rate_idr', 'note') AND NOT attisdropped)
                FROM unnest(%s::text[]) AS tables(name)
            """, (tables.split(),)).fetchone()[0]:
                raise HTTPException(status_code=503, detail="Service not ready")
    except (KeyError, RuntimeError, ValueError, psycopg.Error):
        raise HTTPException(status_code=503, detail="Service not ready") from None
    return {"ready": True}


def _verified_account(db: DB, username: str, password: SecretStr) -> dict | None:
    row = db.execute(
        "SELECT id, username, password_hash, is_admin FROM users WHERE username = %s", (username,),
    ).fetchone()
    try:
        hasher.verify(row["password_hash"] if row else DUMMY_HASH, password.get_secret_value())
    except (VerificationError, InvalidHashError):
        return None
    return row


def _limit_login(request: Request, db: DB, *, demo: bool = False) -> None:
    source = request.client.host if request.client else "unknown"
    if os.getenv("VERCEL") == "1":
        source = request.headers.get("x-vercel-forwarded-for", source)
    digest = hashlib.sha256((("demo:" if demo else "") + source).encode()).digest()
    limit = db.execute("""
        INSERT INTO login_limits AS l (source_hash, attempts, expires_at)
        VALUES (%s, 1, now() + interval '1 minute')
        ON CONFLICT (source_hash) DO UPDATE SET
            attempts = CASE WHEN l.expires_at <= now() THEN 1 ELSE least(l.attempts + 1, 11) END,
            expires_at = CASE WHEN l.expires_at <= now() THEN excluded.expires_at ELSE l.expires_at END
        RETURNING attempts, ceil(extract(epoch FROM expires_at - now()))::int AS retry_after
    """, (digest,)).fetchone()
    if limit["attempts"] == 1:
        db.execute("""
            DELETE FROM login_limits WHERE source_hash IN
                (SELECT source_hash FROM login_limits WHERE expires_at <= now() LIMIT 100 FOR UPDATE SKIP LOCKED)
        """)
    # Persist even a failed attempt and release the lock before expensive Argon2 work.
    db.commit()
    if limit["attempts"] > 10:
        raise HTTPException(status_code=429, detail="Too many login attempts",
                            headers={"Retry-After": str(limit["retry_after"])})


@app.post("/api/v1/auth/login", dependencies=[Depends(csrf)],
          responses={429: {"description": "Retry after the indicated delay"}})
def login(payload: Login, request: Request, response: Response, db: DB) -> User:
    _limit_login(request, db)
    row = _verified_account(db, payload.username, payload.password)
    if row is None:
        raise HTTPException(status_code=401, detail="Invalid credentials")
    return _issue_session(row, response, db)


def _renew_catering_demo(db: DB, buyer: int) -> None:
    """Append a new synthetic exercise only after the previous one ends."""
    # Serialize competing demo logins before checking the last exercise.
    db.execute("SELECT id FROM users WHERE id = %s FOR NO KEY UPDATE", (buyer,))
    previous = db.execute("""
        SELECT status = 'confirmed' OR deadline <= now() AS ended
        FROM requests WHERE owner_id = %s AND category = 'Katering' AND region = 'Bandung'
          AND specification = 'Nasi ayam' AND quantity = 400 AND unit = 'kotak'
          AND budget_idr = 5000000 AND splittable AND status <> 'draft'
        ORDER BY id DESC LIMIT 1
    """, (buyer,)).fetchone()
    if not previous or not previous["ended"]:
        return

    # Follow the slot editor's asset lock order. Never move existing slots or
    # reuse reservations, approvals, or withdrawn interests from another order.
    kitchens = db.execute("""
        SELECT a.id AS asset_id, u.id AS provider, seed.capacity, seed.interested
        FROM (VALUES ('Dapur Sari',150,true), ('Dapur Rasa',150,true), ('Dapur Nusa',100,true),
                     ('Dapur Laras',120,false), ('Dapur Jaya',180,false)) seed(name,capacity,interested)
        JOIN assets a ON a.name = seed.name AND a.unit = 'kotak'
        JOIN asset_access aa ON aa.asset_id = a.id
        JOIN users u ON u.id = aa.user_id AND u.username = replace(lower(seed.name), ' ', '_')
        WHERE NOT u.is_admin AND u.password_hash = '!'
        ORDER BY a.id FOR UPDATE OF a
    """).fetchall()
    if len(kitchens) != 5:
        return
    db.execute("""
        WITH kitchens AS (
            SELECT * FROM jsonb_to_recordset(%s)
                AS seed(asset_id bigint, provider bigint, capacity integer, interested boolean)
        ), schedule AS (
            SELECT greatest(now() + interval '23 days', max(ends_at)) AS start_time
            FROM slots WHERE asset_id IN (SELECT asset_id FROM kitchens)
        ), example AS (
            INSERT INTO requests (owner_id, category, region, specification, unit, quantity, budget_idr,
                                  starts_at, ends_at, deadline, splittable, status)
            SELECT %s, 'Katering', 'Bandung', 'Nasi ayam', 'kotak', 400, 5000000, start_time,
                   start_time + interval '2 hours', now() + interval '21 days', true, 'published'
            FROM schedule RETURNING id, starts_at, ends_at
        ), availability AS (
            INSERT INTO slots (asset_id, starts_at, ends_at, capacity)
            SELECT asset_id, starts_at, ends_at, capacity FROM kitchens CROSS JOIN example
            RETURNING id, asset_id
        )
        INSERT INTO interests (request_id, user_id, slot_id)
        SELECT e.id, k.provider, s.id FROM availability s JOIN kitchens k USING (asset_id)
        CROSS JOIN example e WHERE k.interested
    """, (Jsonb(kitchens), buyer))


@app.post("/api/v1/auth/guest", dependencies=[Depends(csrf)])
def guest_login(payload: GuestLogin, request: Request, response: Response, db: DB) -> User:
    if os.getenv("PELUANG_DEMO") != "1":
        raise HTTPException(status_code=404, detail="Demo disabled")
    if request.cookies.get(SESSION_COOKIE):
        raise HTTPException(status_code=409, detail="Sign out first")
    _limit_login(request, db, demo=True)
    _use_demo_schema(db)
    row = db.execute("""
        SELECT id, username, is_admin, password_hash FROM users
        WHERE username = %s AND NOT is_admin AND password_hash = '!'
    """, (payload.username,)).fetchone()
    if not row:
        raise HTTPException(status_code=503, detail="Demo not ready")
    if payload.username == "panitia":
        _renew_catering_demo(db, row["id"])
    db.execute("DELETE FROM sessions WHERE user_id = %s AND expires_at <= now()", (row["id"],))
    return _issue_session(row, response, db, demo=True)


def _issue_session(row: dict, response: Response, db: DB, *, demo: bool = False) -> User:
    token = (DEMO_PREFIX if demo else "") + secrets.token_urlsafe(32)
    lifetime = DEMO_SECONDS if demo else SESSION_SECONDS
    expires_at = datetime.now(UTC) + timedelta(seconds=lifetime)
    # Recheck after Argon2. FOR SHARE orders the insert against password updates
    # so a concurrent change either revokes this session or prevents its creation.
    inserted = db.execute("""
        INSERT INTO sessions (token_hash, user_id, expires_at)
        SELECT %s, id, %s FROM users WHERE id = %s AND password_hash = %s FOR SHARE
    """, (hashlib.sha256(token.encode()).digest(), expires_at, row["id"], row["password_hash"]))
    if not inserted.rowcount:
        raise HTTPException(status_code=401, detail="Invalid credentials")
    response.set_cookie(SESSION_COOKIE, token, max_age=lifetime, httponly=True,
                        secure=public_origin().startswith("https://"), samesite="strict", path="/")
    response.headers["Cache-Control"] = "no-store"
    return User(username=row["username"], is_admin=row["is_admin"])


@app.get("/api/v1/auth/me")
def me(user: CurrentUser, response: Response) -> User:
    response.headers["Cache-Control"] = "no-store"
    return user


def _clear_session_cookie(response: Response) -> None:
    response.delete_cookie(SESSION_COOKIE, path="/", secure=public_origin().startswith("https://"), httponly=True, samesite="strict")
    response.headers["Cache-Control"] = "no-store"


@app.post("/api/v1/auth/logout", dependencies=[Depends(csrf)], status_code=204)
def logout(request: Request, response: Response, user: CurrentUser, db: DB) -> None:
    token = request.cookies[SESSION_COOKIE]
    db.execute("DELETE FROM sessions WHERE token_hash = %s", (hashlib.sha256(token.encode()).digest(),))
    _clear_session_cookie(response)


@app.post("/api/v1/auth/password", dependencies=[Depends(csrf)], status_code=204)
def change_password(payload: PasswordChange, user: CurrentUser, response: Response, db: DB) -> None:
    row = _verified_account(db, user.username, payload.current_password)
    if row is None:
        raise HTTPException(status_code=403, detail="Incorrect current password")
    if payload.new_password == payload.current_password:
        raise HTTPException(status_code=422, detail="New password must differ from current password")
    updated = db.execute(
        "UPDATE users SET password_hash = %s WHERE id = %s AND password_hash = %s",
        (hasher.hash(payload.new_password.get_secret_value()), row["id"], row["password_hash"]),
    )
    if not updated.rowcount:
        raise HTTPException(status_code=401, detail="Authentication required")
    db.execute("DELETE FROM sessions WHERE user_id = %s", (row["id"],))
    _clear_session_cookie(response)


def _require_admin(user: CurrentUser) -> None:
    if not user.is_admin:
        raise HTTPException(status_code=403, detail="Administrator required")


@app.post("/api/v1/admin/users", dependencies=[Depends(csrf), Depends(_require_admin)], status_code=201)
def create_user(payload: UserCreate, db: DB) -> User:
    # Skip expensive hashing for known duplicates; ON CONFLICT handles simultaneous creates.
    if db.execute("SELECT 1 FROM users WHERE username = %s", (payload.username,)).fetchone() is None:
        row = db.execute("""
            INSERT INTO users (username, password_hash) VALUES (%s, %s)
            ON CONFLICT (username) DO NOTHING RETURNING username, is_admin
        """, (payload.username, hasher.hash(payload.password.get_secret_value()))).fetchone()
        if row:
            return User(**row)
    raise HTTPException(status_code=409, detail="Username already exists")


@app.get("/api/v1/assets")
def list_assets(user: CurrentUser, db: DB) -> list[Asset]:
    rows = db.execute("""
        SELECT id, name, unit FROM assets
        WHERE %s OR id IN (
            SELECT a.asset_id FROM asset_access a JOIN users u ON u.id = a.user_id
            WHERE u.username = %s
        )
        ORDER BY name, id
    """, (user.is_admin, user.username))
    return [Asset(**row) for row in rows]


@app.post("/api/v1/assets", dependencies=[Depends(csrf), Depends(_require_admin)], status_code=201)
def create_asset(payload: AssetInput, db: DB) -> Asset:
    try:
        row = db.execute("INSERT INTO assets (name, unit) VALUES (%s, %s) RETURNING id, name, unit", (payload.name, payload.unit)).fetchone()
        db.commit()
    except psycopg.errors.UniqueViolation:
        db.rollback()
        raise HTTPException(status_code=409, detail="Asset already exists") from None
    return Asset(**row)
