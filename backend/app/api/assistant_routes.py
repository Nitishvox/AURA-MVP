"""Assistant chat endpoint. Calls are authenticated, rate-limited and audited through tools."""
from __future__ import annotations

import sqlite3

from fastapi import APIRouter, Depends, HTTPException, Request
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
