"""Offline-first sync: the Android app pushes local records here when online.

Only whitelisted tables and typed fields are accepted. Every lookup and write
includes the authenticated user id. Client ids make repeated syncs idempotent.
"""
from __future__ import annotations

import json
import sqlite3
import uuid
from datetime import datetime, timezone
from typing import Any, Literal

from fastapi import APIRouter, Depends, Query
from pydantic import BaseModel, Field, ValidationError

from app.auth.dependencies import get_current_user, get_db
from app.database.connection import transaction

router = APIRouter(prefix="/sync", tags=["sync"])

SyncTable = Literal["water_logs", "food_logs", "learning_sessions", "exercise_logs", "sleep_logs", "tasks"]


def _utc(value: datetime | None) -> str | None:
    if value is None:
        return None
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    return value.astimezone(timezone.utc).isoformat()


class SyncWater(BaseModel):
    amount_ml: float = Field(gt=0, le=1500)
    logged_at: datetime
    source: str = Field(default="manual", max_length=24)


class SyncFood(BaseModel):
    food_item_id: str | None = Field(default=None, max_length=80)
    food_name: str = Field(min_length=1, max_length=120)
    meal_type: Literal["breakfast", "lunch", "dinner", "snack"] = "snack"
    quantity: float = Field(default=1, gt=0, le=100)
    serving_grams: float | None = Field(default=None, ge=0, le=5000)
    calories: float = Field(default=0, ge=0, le=10000)
    protein_g: float = Field(default=0, ge=0, le=1000)
    carbs_g: float = Field(default=0, ge=0, le=2000)
    fat_g: float = Field(default=0, ge=0, le=1000)
    fibre_g: float = Field(default=0, ge=0, le=500)
    logged_at: datetime
    source: str = Field(default="manual", max_length=24)
    confidence: str = Field(default="estimate", max_length=24)
    notes: str | None = Field(default=None, max_length=240)


class SyncStudy(BaseModel):
    subject: str = Field(min_length=1, max_length=80)
    topic: str | None = Field(default=None, max_length=160)
    duration_min: int = Field(ge=1, le=720)
    notes: str | None = Field(default=None, max_length=240)
    studied_at: datetime


class SyncExercise(BaseModel):
    activity_type: str = Field(min_length=1, max_length=40)
    duration_min: int = Field(ge=1, le=600)
    intensity: Literal["light", "moderate", "vigorous"] = "moderate"
    notes: str | None = Field(default=None, max_length=240)
    logged_at: datetime


class SyncSleep(BaseModel):
    sleep_start: datetime | None = None
    wake_time: datetime | None = None
    duration_min: int = Field(ge=30, le=960)
    quality: int | None = Field(default=None, ge=1, le=5)
    source: str = Field(default="manual", max_length=24)
    notes: str | None = Field(default=None, max_length=240)
    logged_at: datetime


class SyncTask(BaseModel):
    title: str = Field(min_length=1, max_length=160)
    notes: str | None = Field(default=None, max_length=240)
    priority: Literal["low", "normal", "high"] = "normal"
    status: Literal["pending", "done"] = "pending"
    due_at: datetime | None = None
    completed_at: datetime | None = None
    source: str = Field(default="manual", max_length=24)


MODELS: dict[str, type[BaseModel]] = {
    "water_logs": SyncWater, "food_logs": SyncFood, "learning_sessions": SyncStudy,
    "exercise_logs": SyncExercise, "sleep_logs": SyncSleep, "tasks": SyncTask,
}


class SyncItem(BaseModel):
    table: SyncTable
    client_id: str = Field(min_length=8, max_length=80)
    data: dict[str, Any]


class SyncRequest(BaseModel):
    items: list[SyncItem] = Field(min_length=1, max_length=100)


def _upsert(conn: sqlite3.Connection, user_id: str, table: str, client_id: str, data: dict[str, Any]) -> tuple[str, str]:
    """Insert or update one record. Returns (server_id, status)."""
    now_iso = datetime.now(timezone.utc).isoformat()
    existing = conn.execute(
        f"SELECT id FROM {table} WHERE user_id = ? AND client_id = ?", (user_id, client_id)
    ).fetchone()
    server_id = existing["id"] if existing else str(uuid.uuid4())

    if table == "water_logs":
        values = (data["amount_ml"], _utc(data["logged_at"]), data["source"])
        if existing:
            conn.execute(
                "UPDATE water_logs SET amount_ml = ?, logged_at = ?, source = ? WHERE id = ? AND user_id = ?",
                (*values, server_id, user_id),
            )
        else:
            conn.execute(
                "INSERT INTO water_logs(id, user_id, amount_ml, logged_at, source, client_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                (server_id, user_id, *values, client_id, now_iso),
            )
    elif table == "food_logs":
        values = (
            data.get("food_item_id"), data["food_name"], data["meal_type"], data["quantity"], data.get("serving_grams"),
            data["calories"], data["protein_g"], data["carbs_g"], data["fat_g"], data["fibre_g"],
            _utc(data["logged_at"]), data["source"], data["confidence"], data.get("notes"),
        )
        if existing:
            conn.execute(
                "UPDATE food_logs SET food_item_id=?, food_name=?, meal_type=?, quantity=?, serving_grams=?, calories=?, "
                "protein_g=?, carbs_g=?, fat_g=?, fibre_g=?, logged_at=?, source=?, confidence=?, notes=? WHERE id=? AND user_id=?",
                (*values, server_id, user_id),
            )
        else:
            conn.execute(
                "INSERT INTO food_logs(id, user_id, food_item_id, food_name, meal_type, quantity, serving_grams, calories, "
                "protein_g, carbs_g, fat_g, fibre_g, logged_at, source, confidence, notes, client_id, created_at) "
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (server_id, user_id, *values, client_id, now_iso),
            )
    elif table == "learning_sessions":
        values = (data["subject"], data.get("topic"), data["duration_min"], data.get("notes"), _utc(data["studied_at"]))
        if existing:
            conn.execute(
                "UPDATE learning_sessions SET subject=?, topic=?, duration_min=?, notes=?, studied_at=? WHERE id=? AND user_id=?",
                (*values, server_id, user_id),
            )
        else:
            conn.execute(
                "INSERT INTO learning_sessions(id, user_id, subject, topic, duration_min, notes, studied_at, client_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (server_id, user_id, *values, client_id, now_iso),
            )
    elif table == "exercise_logs":
        values = (data["activity_type"], data["duration_min"], data["intensity"], data.get("notes"), _utc(data["logged_at"]))
        if existing:
            conn.execute(
                "UPDATE exercise_logs SET activity_type=?, duration_min=?, intensity=?, notes=?, logged_at=? WHERE id=? AND user_id=?",
                (*values, server_id, user_id),
            )
        else:
            conn.execute(
                "INSERT INTO exercise_logs(id, user_id, activity_type, duration_min, intensity, notes, logged_at, client_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (server_id, user_id, *values, client_id, now_iso),
            )
    elif table == "sleep_logs":
        values = (
            _utc(data.get("sleep_start")), _utc(data.get("wake_time")), data["duration_min"], data.get("quality"),
            data["source"], data.get("notes"), _utc(data["logged_at"]),
        )
        if existing:
            conn.execute(
                "UPDATE sleep_logs SET sleep_start=?, wake_time=?, duration_min=?, quality=?, source=?, notes=?, logged_at=? WHERE id=? AND user_id=?",
                (*values, server_id, user_id),
            )
        else:
            conn.execute(
                "INSERT INTO sleep_logs(id, user_id, sleep_start, wake_time, duration_min, quality, source, notes, logged_at, client_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (server_id, user_id, *values, client_id, now_iso),
            )
    elif table == "tasks":
        values = (
            data["title"], data.get("notes"), data["priority"], data["status"], _utc(data.get("due_at")),
            _utc(data.get("completed_at")), data["source"], now_iso,
        )
        if existing:
            conn.execute(
                "UPDATE tasks SET title=?, notes=?, priority=?, status=?, due_at=?, completed_at=?, source=?, updated_at=? WHERE id=? AND user_id=?",
                (*values, server_id, user_id),
            )
        else:
            conn.execute(
                "INSERT INTO tasks(id, user_id, title, notes, priority, status, due_at, completed_at, source, client_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (server_id, user_id, *values[:7], client_id, now_iso, now_iso),
            )
    conn.execute(
        "INSERT INTO sync_receipts(id, user_id, client_table, client_id, server_id, received_at) VALUES (?, ?, ?, ?, ?, ?) "
        "ON CONFLICT(user_id, client_table, client_id) DO UPDATE SET server_id = excluded.server_id, received_at = excluded.received_at",
        (str(uuid.uuid4()), user_id, table, client_id, server_id, now_iso),
    )
    return server_id, "updated" if existing else "created"


@router.post("/push")
def sync_push(body: SyncRequest, conn: sqlite3.Connection = Depends(get_db), user: dict = Depends(get_current_user)):
    prepared: list[tuple[SyncItem, dict[str, Any]]] = []
    rejected: list[dict[str, Any]] = []
    for item in body.items:
        model = MODELS[item.table]
        try:
            validated = model.model_validate(item.data)
        except ValidationError:
            rejected.append({"table": item.table, "client_id": item.client_id, "status": "rejected", "reason": "invalid_data"})
            continue
        prepared.append((item, validated.model_dump()))

    results: list[dict[str, Any]] = []
    with transaction(conn) as tx:
        for item, data in prepared:
            server_id, status = _upsert(tx, user["id"], item.table, item.client_id, data)
            results.append({"table": item.table, "client_id": item.client_id, "status": "synced", "server_id": server_id, "result": status})
        if prepared:
            tx.execute(
                "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'sync', 'sync.push', 1, ?, ?)",
                (str(uuid.uuid4()), user["id"], json.dumps({"count": len(prepared)}), datetime.now(timezone.utc).isoformat()),
            )
    return {"results": results + rejected, "synced": len(results), "rejected": len(rejected)}


@router.get("/pull")
def sync_pull(
    limit: int = Query(default=1000, ge=1, le=5000),
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    """Return this user's saved records in the same shape as /sync/push.

    A device signs in, pushes its local records, then pulls these records to
    restore history from the server. Rows created by the assistant on another
    device carry their server id as client_id so they stay stable.
    """
    user_id = user["id"]
    items: list[dict[str, Any]] = []

    def add(table: str, rows: list[sqlite3.Row], mapper) -> None:
        for row in rows:
            items.append({
                "table": table,
                "client_id": row["client_id"] or row["id"],
                "data": mapper(row),
            })

    add("water_logs", conn.execute(
        "SELECT * FROM water_logs WHERE user_id = ? ORDER BY created_at ASC LIMIT ?", (user_id, limit),
    ).fetchall(), lambda r: {
        "amount_ml": r["amount_ml"], "logged_at": r["logged_at"], "source": r["source"],
    })
    add("food_logs", conn.execute(
        "SELECT * FROM food_logs WHERE user_id = ? ORDER BY created_at ASC LIMIT ?", (user_id, limit),
    ).fetchall(), lambda r: {
        "food_item_id": r["food_item_id"], "food_name": r["food_name"], "meal_type": r["meal_type"],
        "quantity": r["quantity"], "serving_grams": r["serving_grams"], "calories": r["calories"],
        "protein_g": r["protein_g"], "carbs_g": r["carbs_g"], "fat_g": r["fat_g"],
        "fibre_g": r["fibre_g"], "logged_at": r["logged_at"], "source": r["source"],
        "confidence": r["confidence"], "notes": r["notes"],
    })
    add("learning_sessions", conn.execute(
        "SELECT * FROM learning_sessions WHERE user_id = ? ORDER BY created_at ASC LIMIT ?", (user_id, limit),
    ).fetchall(), lambda r: {
        "subject": r["subject"], "topic": r["topic"], "duration_min": r["duration_min"],
        "notes": r["notes"], "studied_at": r["studied_at"],
    })
    add("exercise_logs", conn.execute(
        "SELECT * FROM exercise_logs WHERE user_id = ? ORDER BY created_at ASC LIMIT ?", (user_id, limit),
    ).fetchall(), lambda r: {
        "activity_type": r["activity_type"], "duration_min": r["duration_min"],
        "intensity": r["intensity"], "notes": r["notes"], "logged_at": r["logged_at"],
    })
    add("sleep_logs", conn.execute(
        "SELECT * FROM sleep_logs WHERE user_id = ? ORDER BY created_at ASC LIMIT ?", (user_id, limit),
    ).fetchall(), lambda r: {
        "sleep_start": r["sleep_start"], "wake_time": r["wake_time"], "duration_min": r["duration_min"],
        "quality": r["quality"], "source": r["source"], "notes": r["notes"], "logged_at": r["logged_at"],
    })
    add("tasks", conn.execute(
        "SELECT * FROM tasks WHERE user_id = ? ORDER BY created_at ASC LIMIT ?", (user_id, limit),
    ).fetchall(), lambda r: {
        "title": r["title"], "notes": r["notes"], "priority": r["priority"], "status": r["status"],
        "due_at": r["due_at"], "completed_at": r["completed_at"], "source": r["source"],
    })
    return {"items": items, "count": len(items)}
