"""Assistant chat endpoint. Calls are authenticated, rate-limited and audited through tools."""
from __future__ import annotations

import json
import sqlite3
import uuid
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Query, Request
from pydantic import BaseModel, Field

from app.auth.dependencies import get_current_user, get_db, get_settings
from app.config import Settings
from app.orchestration.supervisor import Supervisor
from app.security.rate_limit import check_assistant_rate

router = APIRouter(prefix="/assistant", tags=["assistant"])


class MessageRequest(BaseModel):
    message: str = Field(min_length=1, max_length=2000)
    session_id: str | None = Field(default=None, max_length=80)
    idempotency_key: str | None = Field(default=None, max_length=128)


@router.post("/message")
async def assistant_message(
    body: MessageRequest,
    request: Request,
    conn: sqlite3.Connection = Depends(get_db),
    settings: Settings = Depends(get_settings),
    user: dict = Depends(get_current_user),
):
    check_assistant_rate(user["id"])
    message = " ".join(body.message.split())
    if not message:
        raise HTTPException(status_code=422, detail="Message is empty.")
    supervisor: Supervisor = getattr(request.app.state, "supervisor", None) or Supervisor(settings)
    result = await supervisor.handle_message(
        conn, user, message, session_id=body.session_id, idempotency_key=body.idempotency_key
    )
    return result


@router.get("/history")
def assistant_history(
    limit: int = Query(default=20, ge=1, le=100),
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    """Return the signed-in user's saved conversation sessions and messages."""
    sessions = conn.execute(
        "SELECT id, title, created_at, updated_at FROM conversation_sessions WHERE user_id = ? "
        "ORDER BY updated_at DESC, rowid DESC LIMIT ?",
        (user["id"], limit),
    ).fetchall()
    output = []
    for session in sessions:
        rows = conn.execute(
            "SELECT id, role, content, actions_json, created_at FROM conversation_messages "
            "WHERE user_id = ? AND session_id = ? ORDER BY created_at ASC, rowid ASC",
            (user["id"], session["id"]),
        ).fetchall()
        messages = []
        for row in rows:
            try:
                actions = json.loads(row["actions_json"]) if row["actions_json"] else []
            except (TypeError, ValueError):
                actions = []
            messages.append({
                "id": row["id"], "role": row["role"], "content": row["content"],
                "actions": actions, "created_at": row["created_at"],
            })
        output.append({
            "id": session["id"], "title": session["title"],
            "created_at": session["created_at"], "updated_at": session["updated_at"],
            "messages": messages,
        })
    return {"sessions": output, "count": len(output)}


@router.delete("/history")
def clear_assistant_history(
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    """Delete all saved conversations for the signed-in user. Logs stay unchanged."""
    now = datetime.now(timezone.utc).isoformat()
    try:
        conn.execute("BEGIN IMMEDIATE")
        conn.execute("DELETE FROM conversation_sessions WHERE user_id = ?", (user["id"],))
        conn.execute(
            "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'user', 'assistant.history.clear', 1, '{}', ?)",
            (str(uuid.uuid4()), user["id"], now),
        )
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    return {"deleted": True}
