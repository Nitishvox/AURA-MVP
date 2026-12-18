"""Credential vault API. Secrets are write-only: responses contain only a masked hint."""
from __future__ import annotations

import sqlite3

from fastapi import APIRouter, Depends, HTTPException, Path
from pydantic import BaseModel, Field

from app.auth.dependencies import get_current_user, get_db, get_settings
from app.config import Settings
from app.llm.key_vault import (
    CredentialError,
    delete_credential,
    list_credentials,
    test_credential,
    upsert_credential,
)

router = APIRouter(prefix="/credentials", tags=["credentials"])


class CredentialUpsert(BaseModel):
    provider: str = Field(pattern="^(groq|inworld|tavily)$")
    api_key: str | None = Field(default=None, max_length=512)
    model: str | None = Field(default=None, max_length=120)
    label: str | None = Field(default=None, max_length=60)
    is_active: bool | None = None
    enabled: bool | None = None


def _http_error(exc: CredentialError) -> HTTPException:
    return HTTPException(status_code=exc.status_code, detail=exc.message)


@router.get("")
def get_credentials(conn: sqlite3.Connection = Depends(get_db), user: dict = Depends(get_current_user)):
    return list_credentials(conn, user["id"])


@router.put("/{slot}")
def put_credential(
    body: CredentialUpsert,
    slot: int = Path(ge=1, le=25),
    conn: sqlite3.Connection = Depends(get_db),
    settings: Settings = Depends(get_settings),
    user: dict = Depends(get_current_user),
):
    try:
        conn.execute("BEGIN IMMEDIATE")
        result = upsert_credential(
            conn, settings, user["id"], slot, body.provider, body.api_key,
            body.model, body.label, body.is_active, body.enabled,
        )
        conn.commit()
        return result
    except CredentialError as exc:
        conn.rollback()
        raise _http_error(exc) from exc
    except Exception:
        conn.rollback()
        raise


@router.delete("/{slot}")
def remove_credential(
    slot: int = Path(ge=1, le=25),
    conn: sqlite3.Connection = Depends(get_db),
    user: dict = Depends(get_current_user),
):
    try:
        conn.execute("BEGIN IMMEDIATE")
        delete_credential(conn, user["id"], slot)
        conn.commit()
    except CredentialError as exc:
        conn.rollback()
        raise _http_error(exc) from exc
    return {"deleted": True, "slot": slot}


@router.post("/{slot}/test")
def test_credential_endpoint(
    slot: int = Path(ge=1, le=25),
    conn: sqlite3.Connection = Depends(get_db),
    settings: Settings = Depends(get_settings),
    user: dict = Depends(get_current_user),
):
    try:
        result = test_credential(conn, settings, user["id"], slot)
        conn.commit()
        return result
    except CredentialError as exc:
        raise _http_error(exc) from exc
