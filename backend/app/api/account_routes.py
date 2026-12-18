"""Account-level data export and deletion (privacy rights). No secrets are exported."""
from __future__ import annotations

import json
import sqlite3
import uuid
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel

from app.auth.dependencies import get_current_user, get_db
from app.security.passwords import verify_password

router = APIRouter(prefix="/account", tags=["account"])

EXPORT_TABLES = [
    "user_preferences", "consents", "memory_records", "conversation_sessions", "conversation_messages",
    "learning_goals", "courses", "learning_sessions", "learning_tasks", "food_logs", "water_logs",
    "hydration_preferences", "exercise_logs", "sleep_logs", "health_observations", "tasks",
    "daily_schedules", "reminders", "notification_preferences", "research_sessions", "travel_logs",
    "analytics_snapshots",
]


class DeleteAccountRequest(BaseModel):
    password: str


@router.get("/export")
def export_account(conn: sqlite3.Connection = Depends(get_db), user: dict = Depends(get_current_user)):
    now_iso = datetime.now(timezone.utc).isoformat()
    data: dict = {
        "exported_at": now_iso,
        "format": "aura-export-v1",
        "user": {"id": user["id"], "email": user["email"], "name": user["name"], "timezone": user["timezone"]},
        "data": {},
    }
    for table in EXPORT_TABLES:
        rows = conn.execute(f"SELECT * FROM {table} WHERE user_id = ?", (user["id"],)).fetchall()
        data["data"][table] = [dict(row) for row in rows]
    credentials = conn.execute(
        "SELECT slot_number, kind, provider, model, label, is_active, enabled, status, last_tested_at, updated_at "
        "FROM api_credentials WHERE user_id = ? ORDER BY slot_number",
        (user["id"],),
    ).fetchall()
    data["credentials_metadata"] = [dict(row) for row in credentials]
    data["note"] = "API keys and password hashes are never included in exports."
    conn.execute(
        "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'user', 'account.export', 1, '{}', ?)",
        (str(uuid.uuid4()), user["id"], now_iso),
    )
    conn.commit()
    return data


@router.delete("")
def delete_account(
    body: DeleteAccountRequest,
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    row = conn.execute("SELECT password_hash FROM users WHERE id = ?", (user["id"],)).fetchone()
    if row is None or not verify_password(body.password, row["password_hash"]):
        raise HTTPException(status_code=403, detail="Password is incorrect. Your account was not deleted.")
    now_iso = datetime.now(timezone.utc).isoformat()
    try:
        conn.execute("BEGIN IMMEDIATE")
        conn.execute(
            "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'user', 'account.delete', 1, '{}', ?)",
            (str(uuid.uuid4()), user["id"], now_iso),
        )
        conn.execute("DELETE FROM users WHERE id = ?", (user["id"],))
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    return {"deleted": True}
