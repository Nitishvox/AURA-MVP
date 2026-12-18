"""Voice synthesis endpoint. Keys stay on the server; failures return a text-fallback signal."""
from __future__ import annotations

import sqlite3

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from app.auth.dependencies import get_current_user, get_db, get_settings
from app.config import Settings
from app.llm.key_vault import CredentialBusy, CredentialError, record_runtime_health, resolve_credential
from app.security.rate_limit import check_assistant_rate
from app.voice.tts import TTSError, TTSNotConfigured, synthesize_speech

router = APIRouter(prefix="/voice", tags=["voice"])


class TTSRequest(BaseModel):
    text: str = Field(min_length=1, max_length=600)
    voice: str | None = Field(default=None, max_length=40)


@router.post("/tts")
def tts(
    body: TTSRequest,
    conn: sqlite3.Connection = Depends(get_db),
    settings: Settings = Depends(get_settings),
    user: dict = Depends(get_current_user),
):
    check_assistant_rate(user["id"])
    if not " ".join(body.text.split()):
        raise HTTPException(status_code=422, detail="Text is empty.")
    # The user's explicitly active Inworld vault slot, if any, takes priority over the server env key.
    try:
        resolved = resolve_credential(conn, settings, user["id"], "inworld")
    except CredentialBusy as exc:
        raise HTTPException(
            status_code=429,
            detail={"code": "credential_busy", "message": str(exc)},
            headers={"Retry-After": "30"},
        ) from exc
    except CredentialError as exc:
        raise HTTPException(status_code=503, detail={"code": "tts_not_configured", "message": exc.message}) from exc
    credential_id = resolved.credential_id if resolved else None
    # The raw spoken text is not written to logs or the database.
    try:
        result = synthesize_speech(
            body.text,
            settings,
            body.voice,
            api_key=resolved.api_key if resolved else None,
            model=resolved.model if resolved else None,
        )
        if credential_id:
            record_runtime_health(conn, credential_id, "healthy")
            conn.commit()
        return result
    except TTSNotConfigured as exc:
        if credential_id:
            record_runtime_health(conn, credential_id, "error", "Voice service is unavailable.")
            conn.commit()
        raise HTTPException(status_code=503, detail={"code": "tts_not_configured", "message": str(exc)}) from exc
    except TTSError as exc:
        if credential_id:
            record_runtime_health(conn, credential_id, "error", "Voice service is unavailable.")
            conn.commit()
        raise HTTPException(status_code=502, detail={"code": "tts_unavailable", "message": str(exc)}) from exc
