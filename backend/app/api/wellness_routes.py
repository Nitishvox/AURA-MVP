"""Wellness summary, hydration preferences and health reference endpoints."""
from __future__ import annotations

import json
import sqlite3
from datetime import date, datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException, Query
from pydantic import BaseModel, Field, field_validator

from app.analytics.service import get_daily_summary, save_snapshot
from app.auth.dependencies import get_current_user, get_db, get_settings
from app.config import Settings

router = APIRouter(prefix="/wellness", tags=["wellness"])


class HydrationPrefs(BaseModel):
    daily_goal_ml: float = Field(ge=250, le=6000)
    glass_ml: float = Field(ge=50, le=1000)
    quiet_start: str = Field(pattern=r"^([01]\d|2[0-3]):[0-5]\d$")
    quiet_end: str = Field(pattern=r"^([01]\d|2[0-3]):[0-5]\d$")
    reminders_enabled: bool = False
    fluid_restriction_ml: float | None = Field(default=None, ge=0, le=10000)


@router.get("/summary")
def wellness_summary(
    local_date: date | None = Query(default=None),
    tz_offset_minutes: int = Query(default=330, ge=-840, le=840),
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    if local_date is None:
        # Use the caller's local day, not the server's calendar day.
        local_date = (datetime.now(timezone.utc) + timedelta(minutes=tz_offset_minutes)).date()
    summary = get_daily_summary(conn, user["id"], local_date, tz_offset_minutes)
    save_snapshot(conn, user["id"], summary)
    conn.commit()
    return summary


@router.get("/preferences")
def get_hydration_preferences(conn: sqlite3.Connection = Depends(get_db), user: dict = Depends(get_current_user)):
    row = conn.execute("SELECT * FROM hydration_preferences WHERE user_id = ?", (user["id"],)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Preferences not found.")
    return {
        "daily_goal_ml": row["daily_goal_ml"], "glass_ml": row["glass_ml"],
        "quiet_start": row["quiet_start"], "quiet_end": row["quiet_end"],
        "reminders_enabled": bool(row["reminders_enabled"]),
        "fluid_restriction_ml": row["fluid_restriction_ml"],
    }


@router.put("/preferences")
def put_hydration_preferences(
    body: HydrationPrefs,
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    now = datetime.now(timezone.utc).isoformat()
    conn.execute(
        """
        UPDATE hydration_preferences SET daily_goal_ml = ?, glass_ml = ?, quiet_start = ?, quiet_end = ?,
            reminders_enabled = ?, fluid_restriction_ml = ?, updated_at = ? WHERE user_id = ?
        """,
        (
            body.daily_goal_ml, body.glass_ml, body.quiet_start, body.quiet_end,
            int(body.reminders_enabled), body.fluid_restriction_ml, now, user["id"],
        ),
    )
    conn.commit()
    return {"updated": True}


@router.get("/references")
def health_references(settings: Settings = Depends(get_settings), _user: dict = Depends(get_current_user)):
    directory = settings.data_path / "health-references"
    references = []
    if directory.exists():
        for path in sorted(directory.glob("*.json")):
            references.append(json.loads(path.read_text(encoding="utf-8")))
    return {
        "references": references,
        "note": "General population guidance only. AURA does not diagnose conditions or replace a clinician.",
    }
