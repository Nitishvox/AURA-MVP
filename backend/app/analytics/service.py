"""Daily wellness summary and transparent, log-based balance scores."""
from __future__ import annotations

import json
import sqlite3
from datetime import date, datetime, time, timedelta, timezone


def day_bounds_utc(local_date: date, tz_offset_minutes: int) -> tuple[str, str]:
    """Convert a local calendar day to UTC bounds. tz_offset_minutes is local minus UTC."""
    tz = timezone(timedelta(minutes=tz_offset_minutes))
    start = datetime.combine(local_date, time.min, tzinfo=tz).astimezone(timezone.utc)
    end = start + timedelta(days=1)
    return start.isoformat(), end.isoformat()


def _clamp(value: float) -> float:
    return round(max(0.0, min(100.0, value)), 1)


def _duration_score(minutes: float, target: float) -> float:
    if minutes <= 0:
        return 0.0
    return _clamp(minutes / target * 100.0)


def _sum(conn: sqlite3.Connection, sql: str, params: tuple) -> sqlite3.Row:
    return conn.execute(sql, params).fetchone()


def get_daily_summary(
    conn: sqlite3.Connection, user_id: str, local_date: date, tz_offset_minutes: int
) -> dict:
    start, end = day_bounds_utc(local_date, tz_offset_minutes)
    water = _sum(
        conn,
        "SELECT COALESCE(SUM(amount_ml), 0) AS total_ml, COUNT(*) AS entries FROM water_logs WHERE user_id = ? AND logged_at >= ? AND logged_at < ?",
        (user_id, start, end),
    )
    food = _sum(
        conn,
        "SELECT COALESCE(SUM(calories), 0) AS calories, COALESCE(SUM(protein_g), 0) AS protein_g, COALESCE(SUM(carbs_g), 0) AS carbs_g, COALESCE(SUM(fat_g), 0) AS fat_g, COALESCE(SUM(fibre_g), 0) AS fibre_g, COUNT(*) AS entries FROM food_logs WHERE user_id = ? AND logged_at >= ? AND logged_at < ?",
        (user_id, start, end),
    )
    study = _sum(
        conn,
        "SELECT COALESCE(SUM(duration_min), 0) AS minutes, COUNT(*) AS entries FROM learning_sessions WHERE user_id = ? AND studied_at >= ? AND studied_at < ?",
        (user_id, start, end),
    )
    exercise = _sum(
        conn,
        "SELECT COALESCE(SUM(duration_min), 0) AS minutes, COUNT(*) AS entries FROM exercise_logs WHERE user_id = ? AND logged_at >= ? AND logged_at < ?",
        (user_id, start, end),
    )
    sleep = _sum(
        conn,
        "SELECT COALESCE(SUM(duration_min), 0) AS minutes, AVG(quality) AS quality, COUNT(*) AS entries FROM sleep_logs WHERE user_id = ? AND logged_at >= ? AND logged_at < ?",
        (user_id, start, end),
    )
    hydration_pref = conn.execute(
        "SELECT * FROM hydration_preferences WHERE user_id = ?", (user_id,)
    ).fetchone()
    goal_ml = float(hydration_pref["daily_goal_ml"]) if hydration_pref else 2000.0
    restriction_ml = hydration_pref["fluid_restriction_ml"] if hydration_pref else None
    effective_goal = min(goal_ml, float(restriction_ml)) if restriction_ml is not None else goal_ml

    water_ml = float(water["total_ml"])
    calories = float(food["calories"])
    protein = float(food["protein_g"])
    fibre = float(food["fibre_g"])
    exercise_min = float(exercise["minutes"])
    sleep_min = float(sleep["minutes"])
    study_min = float(study["minutes"])

    hydration_score = _clamp(water_ml / effective_goal * 100.0) if effective_goal > 0 else 0.0
    if food["entries"] == 0:
        nutrition_score = 0.0
    else:
        protein_part = _clamp(protein / 60.0 * 100.0)
        fibre_part = _clamp(fibre / 25.0 * 100.0)
        if calories < 1200:
            calorie_part = _clamp(calories / 1200.0 * 100.0)
        elif calories <= 2500:
            calorie_part = 100.0
        else:
            calorie_part = _clamp(100.0 - (calories - 2500.0) / 10.0)
        nutrition_score = round(0.45 * protein_part + 0.25 * fibre_part + 0.30 * calorie_part, 1)
    activity_score = _duration_score(exercise_min, 150.0 / 7.0)
    if sleep["entries"] == 0:
        sleep_score = 0.0
    else:
        factor = 100.0 if 420 <= sleep_min <= 540 else _clamp(100.0 - abs(sleep_min - 480.0) / 4.8)
        quality = float(sleep["quality"]) if sleep["quality"] is not None else 3.0
        sleep_score = round(0.8 * factor + 0.2 * (quality / 5.0 * 100.0), 1)
    learning_score = _duration_score(study_min, 60.0)

    scores = {
        "hydration": hydration_score,
        "nutrition": nutrition_score,
        "activity": activity_score,
        "sleep": sleep_score,
        "learning": learning_score,
    }
    life_score = round(
        0.20 * hydration_score + 0.25 * nutrition_score + 0.20 * activity_score + 0.25 * sleep_score + 0.10 * learning_score,
        1,
    )
    tasks_total = conn.execute(
        "SELECT COUNT(*) AS c FROM tasks WHERE user_id = ? AND status = 'pending'", (user_id,)
    ).fetchone()["c"]
    tasks_done = conn.execute(
        "SELECT COUNT(*) AS c FROM tasks WHERE user_id = ? AND status = 'done' AND completed_at >= ? AND completed_at < ?",
        (user_id, start, end),
    ).fetchone()["c"]

    return {
        "date": local_date.isoformat(),
        "window_utc": {"start": start, "end": end},
        "hydration": {"total_ml": round(water_ml, 1), "goal_ml": goal_ml, "effective_goal_ml": effective_goal,
                       "fluid_restriction_ml": restriction_ml, "entries": water["entries"]},
        "nutrition": {"calories": round(calories, 1), "protein_g": round(protein, 1), "carbs_g": round(float(food["carbs_g"]), 1),
                       "fat_g": round(float(food["fat_g"]), 1), "fibre_g": round(fibre, 1), "entries": food["entries"]},
        "learning": {"minutes": int(study_min), "entries": study["entries"]},
        "exercise": {"minutes": int(exercise_min), "entries": exercise["entries"],
                      "weekly_target_min": 150, "note": "WHO general guidance for adults; not a personal prescription."},
        "sleep": {"minutes": int(sleep_min), "hours": round(sleep_min / 60.0, 1),
                   "avg_quality": round(float(sleep["quality"]), 1) if sleep["quality"] is not None else None,
                   "entries": sleep["entries"]},
        "tasks": {"pending": tasks_total, "completed_today": tasks_done},
        "scores": scores,
        "life_score": life_score,
        "score_note": "Balance score is based only on what you logged today. Missing logs are not proof of inactivity. It is not a medical score.",
        "disclaimer": "Nutrition values are rounded estimates. Nothing here is medical advice.",
    }


def save_snapshot(conn: sqlite3.Connection, user_id: str, summary: dict) -> None:
    conn.execute(
        "INSERT INTO analytics_snapshots(id, user_id, snapshot_date, data_json, created_at) VALUES (?, ?, ?, ?, ?) "
        "ON CONFLICT(user_id, snapshot_date) DO UPDATE SET data_json = excluded.data_json, created_at = excluded.created_at",
        (f"snap-{user_id}-{summary['date']}", user_id, summary["date"], json.dumps(summary), datetime.now(timezone.utc).isoformat()),
    )
