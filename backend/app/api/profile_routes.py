"""User profile and preferences stored on the server.

The Android app can save a name, time zone, theme and onboarding state here so a
sign-in on another device restores the same settings.
"""
from __future__ import annotations

import json
import sqlite3
import uuid
from datetime import datetime, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field, field_validator

from app.auth.dependencies import get_current_user, get_db
from app.database.seed import ensure_user_defaults

router = APIRouter(prefix="/profile", tags=["profile"])


class ProfileUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=80)
    timezone: str | None = Field(default=None, max_length=64)
    theme: str | None = Field(default=None, pattern="^(dark|light|system)$")
    locale: str | None = Field(default=None, max_length=16)
    onboarded: bool | None = None

    @field_validator("name")
    @classmethod
    def clean_name(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = " ".join(value.split())
        if not cleaned:
            raise ValueError("Name is required.")
        return cleaned

    @field_validator("timezone")
    @classmethod
    def valid_timezone(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = value.strip()
        try:
            ZoneInfo(cleaned)
        except (ZoneInfoNotFoundError, ValueError) as exc:
            raise ValueError("Enter a valid time zone, for example Asia/Kolkata.") from exc
        return cleaned


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _read_profile(conn: sqlite3.Connection, user_id: str) -> dict:
    row = conn.execute(
        "SELECT u.id, u.email, u.name, u.timezone, u.created_at, "
        "p.theme, p.locale, p.onboarded, p.updated_at "
        "FROM users u JOIN user_preferences p ON p.user_id = u.id WHERE u.id = ?",
        (user_id,),
    ).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Account not found.")
    return {
        "id": row["id"],
        "email": row["email"],
        "name": row["name"],
        "timezone": row["timezone"],
        "theme": row["theme"],
        "locale": row["locale"],
        "onboarded": bool(row["onboarded"]),
        "created_at": row["created_at"],
        "updated_at": row["updated_at"],
    }


@router.get("")
def get_profile(conn: sqlite3.Connection = Depends(get_db), user: dict = Depends(get_current_user)):
    ensure_user_defaults(conn, user["id"], _now_iso())
    conn.commit()
    return _read_profile(conn, user["id"])


@router.put("")
def update_profile(
    body: ProfileUpdate,
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    now = _now_iso()
    ensure_user_defaults(conn, user["id"], now)
    conn.commit()
    changed: list[str] = []
    try:
        conn.execute("BEGIN IMMEDIATE")
        if body.name is not None:
            conn.execute("UPDATE users SET name = ?, updated_at = ? WHERE id = ?", (body.name, now, user["id"]))
            changed.append("name")
        if body.timezone is not None:
            conn.execute("UPDATE users SET timezone = ?, updated_at = ? WHERE id = ?", (body.timezone, now, user["id"]))
            changed.append("timezone")
        if body.theme is not None:
            conn.execute("UPDATE user_preferences SET theme = ?, updated_at = ? WHERE user_id = ?", (body.theme, now, user["id"]))
            changed.append("theme")
        if body.locale is not None:
            conn.execute("UPDATE user_preferences SET locale = ?, updated_at = ? WHERE user_id = ?", (body.locale, now, user["id"]))
            changed.append("locale")
        if body.onboarded is not None:
            conn.execute(
                "UPDATE user_preferences SET onboarded = ?, updated_at = ? WHERE user_id = ?",
                (int(body.onboarded), now, user["id"]),
            )
            changed.append("onboarded")
        conn.execute("UPDATE user_preferences SET updated_at = ? WHERE user_id = ?", (now, user["id"]))
        conn.execute(
            "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'user', 'profile.update', 1, ?, ?)",
            (str(uuid.uuid4()), user["id"], json.dumps({"fields": changed}), now),
        )
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    profile = _read_profile(conn, user["id"])
    profile["updated_fields"] = changed
    return profile
