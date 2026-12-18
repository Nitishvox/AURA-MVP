"""Registered tool handlers. Each handler writes only its own typed records."""
from __future__ import annotations

import json
import uuid
from datetime import date, datetime, time, timedelta, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from app.analytics.service import day_bounds_utc, get_daily_summary, save_snapshot
from app.food.service import DISCLAIMER, resolve_food, search_foods
from app.search.providers import research_search
from app.tools.gateway import ToolContext, ToolRejected, ToolSpec
from app.tools.schemas import (
    CompleteTaskArgs, CreateTaskArgs, GetSummaryArgs, LogExerciseArgs, LogFoodArgs, LogSleepArgs,
    LogStudyArgs, LogWaterArgs, RememberFactArgs, SearchFoodArgs, SuggestScheduleArgs, WebSearchArgs,
)


def resolve_timezone(name: str) -> timezone | ZoneInfo:
    try:
        return ZoneInfo(name or "Asia/Kolkata")
    except (ZoneInfoNotFoundError, ValueError):
        return timezone(timedelta(hours=5, minutes=30))


def local_parts(ctx: ToolContext) -> tuple[datetime, int]:
    tz = resolve_timezone(ctx.user.get("timezone", "Asia/Kolkata"))
    local_now = ctx.now.astimezone(tz)
    offset = int(local_now.utcoffset().total_seconds() // 60)
    return local_now, offset


def _iso_utc(value: datetime | None, fallback: datetime) -> str:
    value = value or fallback
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    return value.astimezone(timezone.utc).isoformat()


def _num(value: float) -> str:
    return str(int(value)) if float(value).is_integer() else f"{value:.1f}"


def _infer_meal(local_dt: datetime) -> str:
    hour = local_dt.hour
    if hour < 11:
        return "breakfast"
    if hour < 15:
        return "lunch"
    if hour < 18:
        return "snack"
    return "dinner"


def handle_log_water(ctx: ToolContext, args: LogWaterArgs) -> dict:
    logged_at = _iso_utc(args.logged_at, ctx.now)
    prefs = ctx.conn.execute("SELECT * FROM hydration_preferences WHERE user_id = ?", (ctx.user["id"],)).fetchone()
    local_now, offset = local_parts(ctx)
    restriction = prefs["fluid_restriction_ml"] if prefs else None
    goal = float(prefs["daily_goal_ml"]) if prefs else 2000.0
    effective_goal = min(goal, float(restriction)) if restriction is not None else goal

    logged_dt = datetime.fromisoformat(logged_at)
    local_day = logged_dt.astimezone(resolve_timezone(ctx.user.get("timezone", "Asia/Kolkata"))).date()
    start, end = day_bounds_utc(local_day, offset)
    total = ctx.conn.execute(
        "SELECT COALESCE(SUM(amount_ml), 0) AS total FROM water_logs WHERE user_id = ? AND logged_at >= ? AND logged_at < ?",
        (ctx.user["id"], start, end),
    ).fetchone()["total"]
    new_total = float(total) + args.amount_ml
    if restriction is not None and new_total > float(restriction) + 0.001:
        raise ToolRejected(
            f"That entry would pass your clinician-set fluid limit of {_num(float(restriction))} ml for the day "
            f"(logged so far: {_num(float(total))} ml). Nothing was saved."
        )

    log_id = str(uuid.uuid4())
    ctx.conn.execute(
        "INSERT INTO water_logs(id, user_id, amount_ml, logged_at, source, created_at) VALUES (?, ?, ?, ?, ?, ?)",
        (log_id, ctx.user["id"], args.amount_ml, logged_at, args.source, ctx.now.isoformat()),
    )
    message = f"Logged {_num(args.amount_ml)} ml of water. That makes {_num(new_total)} ml today."
    if restriction is not None:
        message += f" Clinician-set daily limit: {_num(float(restriction))} ml."
    elif new_total >= effective_goal > 0:
        message += " You have reached today's fluid goal."
    return {
        "message": message, "log_id": log_id, "amount_ml": args.amount_ml, "total_today_ml": new_total,
        "goal_ml": goal, "fluid_restriction_ml": restriction, "logged_at": logged_at,
    }


def handle_log_food(ctx: ToolContext, args: LogFoodArgs) -> dict:
    food = resolve_food(ctx.conn, args.food_name)
    if food is None:
        raise ToolRejected(
            f"I could not find \"{args.food_name}\" in the food catalogue. Try a specific dish such as idli, "
            "masala dosa, sambar or vegetable biryani. Nothing was saved."
        )
    logged_at = _iso_utc(args.logged_at, ctx.now)
    tz = resolve_timezone(ctx.user.get("timezone", "Asia/Kolkata"))
    local_dt = datetime.fromisoformat(logged_at).astimezone(tz)
    meal_type = args.meal_type or _infer_meal(local_dt)
    q = args.quantity
    values = {
        "calories": round(food["calories"] * q, 1), "protein_g": round(food["protein_g"] * q, 1),
        "carbs_g": round(food["carbs_g"] * q, 1), "fat_g": round(food["fat_g"] * q, 1),
        "fibre_g": round(food["fibre_g"] * q, 1),
    }
    log_id = str(uuid.uuid4())
    ctx.conn.execute(
        """
        INSERT INTO food_logs(id, user_id, food_item_id, food_name, meal_type, quantity, serving_grams,
            calories, protein_g, carbs_g, fat_g, fibre_g, logged_at, source, confidence, notes, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'estimate', ?, ?)
        """,
        (
            log_id, ctx.user["id"], food["id"], food["name"], meal_type, q, round(food["serving_grams"] * q, 1),
            values["calories"], values["protein_g"], values["carbs_g"], values["fat_g"], values["fibre_g"],
            logged_at, args.source, args.notes, ctx.now.isoformat(),
        ),
    )
    message = (
        f"Logged {_num(q)} × {food['name']} for {meal_type}: about {values['calories']:.0f} kcal, "
        f"{values['protein_g']:.1f} g protein. These values are estimates."
    )
    return {
        "message": message, "log_id": log_id, "food_id": food["id"], "food_name": food["name"],
        "meal_type": meal_type, "quantity": q, "calories": values["calories"], "protein_g": values["protein_g"],
        "carbs_g": values["carbs_g"], "fat_g": values["fat_g"], "fibre_g": values["fibre_g"],
        "confidence": "estimate", "source": food["source"], "disclaimer": DISCLAIMER, "logged_at": logged_at,
    }


def handle_log_study(ctx: ToolContext, args: LogStudyArgs) -> dict:
    studied_at = _iso_utc(args.studied_at, ctx.now)
    log_id = str(uuid.uuid4())
    ctx.conn.execute(
        "INSERT INTO learning_sessions(id, user_id, subject, topic, duration_min, notes, studied_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        (log_id, ctx.user["id"], args.subject.strip(), args.topic, args.duration_min, args.notes, studied_at, ctx.now.isoformat()),
    )
    message = f"Logged {args.duration_min} minutes of {args.subject.strip()}"
    if args.topic:
        message += f" — topic: {args.topic.strip()}."
    else:
        message += "."
    return {
        "message": message, "session_id": log_id, "subject": args.subject.strip(), "topic": args.topic,
        "duration_min": args.duration_min, "studied_at": studied_at,
    }


def handle_log_exercise(ctx: ToolContext, args: LogExerciseArgs) -> dict:
    logged_at = _iso_utc(args.logged_at, ctx.now)
    log_id = str(uuid.uuid4())
    label = args.activity_type.replace("_", " ")
    ctx.conn.execute(
        "INSERT INTO exercise_logs(id, user_id, activity_type, duration_min, intensity, notes, logged_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        (log_id, ctx.user["id"], args.activity_type, args.duration_min, args.intensity, args.notes, logged_at, ctx.now.isoformat()),
    )
    return {
        "message": f"Logged {args.duration_min} minutes of {label} ({args.intensity} intensity).",
        "log_id": log_id, "activity_type": args.activity_type, "duration_min": args.duration_min,
        "intensity": args.intensity, "logged_at": logged_at,
    }


def handle_log_sleep(ctx: ToolContext, args: LogSleepArgs) -> dict:
    logged_at = _iso_utc(None, ctx.now)
    log_id = str(uuid.uuid4())
    ctx.conn.execute(
        "INSERT INTO sleep_logs(id, user_id, sleep_start, wake_time, duration_min, quality, source, notes, logged_at, created_at) VALUES (?, ?, ?, ?, ?, ?, 'assistant', ?, ?, ?)",
        (
            log_id, ctx.user["id"], _iso_utc(args.sleep_start, ctx.now) if args.sleep_start else None,
            _iso_utc(args.wake_time, ctx.now) if args.wake_time else None, args.duration_min,
            args.quality, args.notes, logged_at, ctx.now.isoformat(),
        ),
    )
    hours = args.duration_min / 60.0
    message = f"Logged {hours:.1f} hours of sleep"
    if args.quality:
        message += f" with self-reported quality {args.quality}/5"
    message += ". This is your record, not a medical assessment."
    return {
        "message": message, "log_id": log_id, "duration_min": args.duration_min,
        "hours": round(hours, 1), "quality": args.quality, "logged_at": logged_at,
    }


def handle_create_task(ctx: ToolContext, args: CreateTaskArgs) -> dict:
    now_iso = ctx.now.isoformat()
    due_at = _iso_utc(args.due_at, ctx.now) if args.due_at else None
    task_id = str(uuid.uuid4())
    ctx.conn.execute(
        "INSERT INTO tasks(id, user_id, title, notes, priority, status, due_at, source, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 'pending', ?, 'assistant', ?, ?)",
        (task_id, ctx.user["id"], args.title.strip(), args.notes, args.priority, due_at, now_iso, now_iso),
    )
    message = f"Added task: \"{args.title.strip()}\"."
    if due_at:
        tz = resolve_timezone(ctx.user.get("timezone", "Asia/Kolkata"))
        local_due = datetime.fromisoformat(due_at).astimezone(tz)
        message += f" Due {local_due.strftime('%d %b, %I:%M %p')}."
    return {
        "message": message, "task_id": task_id, "title": args.title.strip(), "priority": args.priority,
        "status": "pending", "due_at": due_at,
    }


def handle_complete_task(ctx: ToolContext, args: CompleteTaskArgs) -> dict:
    query = args.title_query.strip().lower()
    row = ctx.conn.execute(
        "SELECT * FROM tasks WHERE user_id = ? AND status = 'pending' AND LOWER(title) LIKE ? ORDER BY created_at DESC LIMIT 1",
        (ctx.user["id"], f"%{query}%"),
    ).fetchone()
    if row is None:
        raise ToolRejected(f"I could not find a pending task that matches \"{args.title_query}\". Nothing changed.")
    now_iso = ctx.now.isoformat()
    ctx.conn.execute(
        "UPDATE tasks SET status = 'done', completed_at = ?, updated_at = ? WHERE id = ? AND user_id = ?",
        (now_iso, now_iso, row["id"], ctx.user["id"]),
    )
    return {"message": f"Marked \"{row['title']}\" as done.", "task_id": row["id"], "title": row["title"], "status": "done"}


def handle_daily_summary(ctx: ToolContext, args: GetSummaryArgs) -> dict:
    local_now, offset = local_parts(ctx)
    target_date = args.local_date or local_now.date()
    summary = get_daily_summary(ctx.conn, ctx.user["id"], target_date, offset)
    save_snapshot(ctx.conn, ctx.user["id"], summary)
    water = summary["hydration"]
    nutrition = summary["nutrition"]
    parts = []
    parts.append(
        f"water {_num(water['total_ml'])}/{_num(water['effective_goal_ml'])} ml" if water["entries"]
        else "no water logged yet"
    )
    parts.append(f"food {_num(nutrition['calories'])} kcal" if nutrition["entries"] else "no food logged yet")
    parts.append(f"study {summary['learning']['minutes']} min" if summary["learning"]["entries"] else "no study logged yet")
    parts.append(f"activity {summary['exercise']['minutes']} min" if summary["exercise"]["entries"] else "no activity logged yet")
    parts.append(f"sleep {summary['sleep']['hours']} h" if summary["sleep"]["entries"] else "no sleep logged yet")
    message = (
        f"Summary for {target_date.strftime('%d %b')}: " + ", ".join(parts)
        + f". Balance score: {summary['life_score']}/100 based only on today's logs."
    )
    return {"message": message, "summary": summary}


def handle_search_food(ctx: ToolContext, args: SearchFoodArgs) -> dict:
    items = search_foods(ctx.conn, args.query, region=args.region, limit=args.limit)
    if not items:
        raise ToolRejected(
            f"No catalogue match for \"{args.query}\". Try a dish name such as idli, dosa, sambar, poha or biryani."
        )
    lines = []
    for item in items[:3]:
        lines.append(
            f"{item['name']}: about {_num(item['calories'])} kcal, {item['protein_g']} g protein, "
            f"{item['carbs_g']} g carbs, {item['fat_g']} g fat per {item['serving_unit']}"
        )
    message = "Estimates from the AURA catalogue — " + "; ".join(lines) + ". Values are rounded, not exact."
    return {"message": message, "items": items, "disclaimer": DISCLAIMER}


def handle_web_search(ctx: ToolContext, args: WebSearchArgs) -> dict:
    search = research_search(ctx.conn, ctx.settings, ctx.user["id"], args.query, args.max_results)
    results = search["results"]
    if not results:
        message = (
            "I could not find reliable sources for that query right now. Check your connection or try more specific words."
        )
    else:
        lines = [f"{index}. {r['title']} — {r['url']}" for index, r in enumerate(results[:3], start=1)]
        message = "Here are the sources I found:\n" + "\n".join(lines)
    ctx.conn.execute(
        "INSERT INTO research_sessions(id, user_id, query, summary, sources_json, provider, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
        (str(uuid.uuid4()), ctx.user["id"], args.query, message, json.dumps(results), search["provider"], ctx.now.isoformat()),
    )
    return {
        "message": message, "query": args.query, "provider": search["provider"], "cached": search["cached"],
        "sources": results,
    }


def handle_remember_fact(ctx: ToolContext, args: RememberFactArgs) -> dict:
    content = " ".join(args.content.split())
    kind = "profile" if content.lower().startswith(("i ", "my ")) else "episodic"
    ctx.conn.execute(
        "INSERT INTO memory_records(id, user_id, kind, content, source, confidence, created_at) VALUES (?, ?, ?, ?, 'assistant', 0.9, ?)",
        (str(uuid.uuid4()), ctx.user["id"], kind, content, ctx.now.isoformat()),
    )
    return {"message": f"I'll remember that: {content}", "kind": kind}


def handle_suggest_schedule(ctx: ToolContext, args: SuggestScheduleArgs) -> dict:
    local_now, _ = local_parts(ctx)
    target = args.local_date or local_now.date()
    try:
        wake_h, wake_m = (int(part) for part in args.wake_time.split(":"))
    except ValueError:
        wake_h, wake_m = 7, 0
    wake = datetime.combine(target, time(wake_h, wake_m))
    blocks = [
        (wake, "Wake up and hydrate (water only if you are thirsty)"),
        (wake + timedelta(hours=1), "Breakfast"),
        (wake + timedelta(hours=2), "Focused learning block (50 min study + 10 min break)"),
        (datetime.combine(target, time(13, 30)), "Lunch and short walk"),
        (datetime.combine(target, time(16, 0)), "Project work block"),
        (datetime.combine(target, time(19, 30)), "Dinner"),
        (datetime.combine(target, time(22, 0)), "Wind down, screens off, sleep preparation"),
    ]
    lines = [f"{when.strftime('%I:%M %p').lstrip('0')} — {label}" for when, label in blocks]
    message = (
        "Here is a suggested plan for " + target.strftime("%d %b") + ". It is a suggestion, not a fixed timetable:\n"
        + "\n".join(lines) + "\nTell me what to change, or ask me to add any of these as tasks."
    )
    return {"message": message, "date": target.isoformat(), "blocks": [{"time": w.strftime("%H:%M"), "activity": l} for w, l in blocks], "saved": False}


def build_registry() -> dict[str, ToolSpec]:
    specs = [
        ToolSpec("log_water", "Log plain water intake in millilitres. Never exceed a clinician-set daily limit.", "hydration_agent", LogWaterArgs, handle_log_water),
        ToolSpec("log_food", "Log one meal or snack from the AURA food catalogue. Nutrition values are estimates.", "food_agent", LogFoodArgs, handle_log_food),
        ToolSpec("log_study_session", "Log a study or learning session with subject, optional topic and duration in minutes.", "learning_agent", LogStudyArgs, handle_log_study),
        ToolSpec("log_exercise", "Log physical activity with type, duration in minutes and intensity.", "exercise_agent", LogExerciseArgs, handle_log_exercise),
        ToolSpec("log_sleep", "Log sleep duration in minutes and optional self-reported quality (1-5). Never diagnose.", "sleep_agent", LogSleepArgs, handle_log_sleep),
        ToolSpec("create_task", "Add a task or reminder item to the user's task list. Use ISO-8601 due_at when a time is given.", "schedule_agent", CreateTaskArgs, handle_create_task),
        ToolSpec("complete_task", "Mark a pending task as done by matching part of its title.", "schedule_agent", CompleteTaskArgs, handle_complete_task),
        ToolSpec("suggest_schedule", "Suggest a day plan without saving it. Use when the user asks to plan their day or timetable.", "schedule_agent", SuggestScheduleArgs, handle_suggest_schedule),
        ToolSpec("get_daily_summary", "Read the user's logged totals and balance score for a day.", "analytics_agent", GetSummaryArgs, handle_daily_summary),
        ToolSpec("search_food", "Search the South Indian food catalogue for calories and macros.", "food_agent", SearchFoodArgs, handle_search_food),
        ToolSpec("web_search", "Search the web and return source links for research questions.", "research_agent", WebSearchArgs, handle_web_search),
        ToolSpec("remember_fact", "Remember a fact or preference the user explicitly asks AURA to remember.", "memory_agent", RememberFactArgs, handle_remember_fact),
    ]
    return {spec.name: spec for spec in specs}
