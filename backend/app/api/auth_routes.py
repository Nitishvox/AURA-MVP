"""Authentication endpoints: register, login and current profile."""
from __future__ import annotations

import re
import sqlite3
import uuid
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Request, status
from pydantic import BaseModel, Field, field_validator

from app.auth.dependencies import get_current_user, get_db, get_settings
from app.config import Settings
from app.database.seed import ensure_user_defaults
from app.security.passwords import hash_password, verify_password
from app.security.rate_limit import check_auth_rate
from app.security.tokens import create_access_token

router = APIRouter(prefix="/auth", tags=["auth"])
EMAIL_RE = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")


class RegisterRequest(BaseModel):
    email: str = Field(min_length=5, max_length=254)
    password: str = Field(min_length=8, max_length=128)
    name: str = Field(min_length=1, max_length=80)
    timezone: str = Field(default="Asia/Kolkata", max_length=64)

    @field_validator("email")
    @classmethod
    def normalize_email(cls, value: str) -> str:
        value = value.strip().lower()
        if not EMAIL_RE.match(value):
            raise ValueError("Enter a valid email address.")
        return value

    @field_validator("name")
    @classmethod
    def clean_name(cls, value: str) -> str:
        value = " ".join(value.split())
        if not value:
            raise ValueError("Name is required.")
        return value


class LoginRequest(BaseModel):
    email: str = Field(min_length=5, max_length=254)
    password: str = Field(min_length=1, max_length=128)

    @field_validator("email")
    @classmethod
    def normalize_email(cls, value: str) -> str:
        return value.strip().lower()


class UserOut(BaseModel):
    id: str
    email: str
    name: str
    timezone: str


class TokenResponse(BaseModel):
    access_token: str
    token_type: str = "bearer"
    expires_at: datetime
    user: UserOut


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _client_ip(request: Request) -> str:
    return request.client.host if request.client else "unknown"


@router.post("/register", response_model=TokenResponse, status_code=status.HTTP_201_CREATED)
def register(
    body: RegisterRequest,
    request: Request,
    conn: sqlite3.Connection = Depends(get_db),
    settings: Settings = Depends(get_settings),
):
    check_auth_rate(_client_ip(request))
    now = _now_iso()
    user_id = str(uuid.uuid4())
    exists = conn.execute("SELECT 1 FROM users WHERE email = ?", (body.email,)).fetchone()
    if exists:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="An account with this email already exists.")
    try:
        password_hash = hash_password(body.password)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    try:
        conn.execute("BEGIN IMMEDIATE")
        conn.execute(
            "INSERT INTO users(id, email, password_hash, name, timezone, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
            (user_id, body.email, password_hash, body.name, body.timezone, now, now),
        )
        ensure_user_defaults(conn, user_id, now)
        conn.execute(
            "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, ?, ?, 1, ?, ?)",
            (str(uuid.uuid4()), user_id, "user", "auth.register", "{}", now),
        )
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    token, expires = create_access_token(user_id, settings)
    return TokenResponse(
        access_token=token, expires_at=expires,
        user=UserOut(id=user_id, email=body.email, name=body.name, timezone=body.timezone),
    )


@router.post("/login", response_model=TokenResponse)
def login(
    body: LoginRequest,
    request: Request,
    conn: sqlite3.Connection = Depends(get_db),
    settings: Settings = Depends(get_settings),
):
    check_auth_rate(_client_ip(request))
    row = conn.execute("SELECT * FROM users WHERE email = ?", (body.email,)).fetchone()
    if row is None or not verify_password(body.password, row["password_hash"]):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Email or password is incorrect.")
    token, expires = create_access_token(row["id"], settings)
    return TokenResponse(
        access_token=token, expires_at=expires,
        user=UserOut(id=row["id"], email=row["email"], name=row["name"], timezone=row["timezone"]),
    )


@router.get("/me", response_model=UserOut)
def me(user: dict = Depends(get_current_user)):
    return UserOut(id=user["id"], email=user["email"], name=user["name"], timezone=user["timezone"])


def read_timezone(conn: sqlite3.Connection, user_id: str) -> str:
    row = conn.execute("SELECT timezone FROM users WHERE id = ?", (user_id,)).fetchone()
    return row["timezone"] if row else "Asia/Kolkata"


def current_utc() -> str:
    return _now_iso()
