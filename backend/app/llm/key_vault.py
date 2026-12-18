"""Encrypted credential vault with 25 slots and explicit activation.

Slots 1-15: primary workloads. Slots 16-20: emergency. Slots 21-25: reserved.
Only one credential per provider is active at a time. AURA never auto-rotates
keys to bypass provider quotas. Plaintext keys are never returned by the API.
"""
from __future__ import annotations

import json
import sqlite3
import uuid
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from typing import Any

import httpx

from app.config import Settings
from app.security.crypto import SecretVault, key_hint

SLOT_LIMITS = {"primary": 15, "emergency": 5, "reserved": 5}
PROVIDERS = {"groq", "inworld", "tavily"}
DEFAULT_MODELS = {"groq": "openai/gpt-oss-120b", "inworld": "inworld-tts-2-flash", "tavily": None}


class CredentialError(Exception):
    def __init__(self, message: str, status_code: int = 400):
        super().__init__(message)
        self.message = message
        self.status_code = status_code


class CredentialBusy(CredentialError):
    def __init__(self, message: str, retry_after: str | None = None):
        super().__init__(message, 429)
        self.retry_after = retry_after


@dataclass(frozen=True)
class ResolvedCredential:
    api_key: str
    provider: str
    model: str | None
    source: str
    credential_id: str | None = None
    slot_number: int | None = None


def slot_kind(slot: int) -> str:
    if 1 <= slot <= 15:
        return "primary"
    if 16 <= slot <= 20:
        return "emergency"
    if 21 <= slot <= 25:
        return "reserved"
    raise CredentialError("Slot number must be between 1 and 25.", 422)


def _now() -> datetime:
    return datetime.now(timezone.utc)


def _iso(dt: datetime) -> str:
    return dt.isoformat()


def credential_out(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"], "slot": row["slot_number"], "kind": row["kind"], "provider": row["provider"],
        "model": row["model"], "label": row["label"], "hint": row["key_hint"],
        "is_active": bool(row["is_active"]), "enabled": bool(row["enabled"]), "status": row["status"],
        "last_error": row["last_error"], "last_tested_at": row["last_tested_at"],
        "rate_limited_until": row["rate_limited_until"], "updated_at": row["updated_at"],
    }


def list_credentials(conn: sqlite3.Connection, user_id: str) -> dict:
    rows = conn.execute(
        "SELECT * FROM api_credentials WHERE user_id = ? ORDER BY slot_number", (user_id,)
    ).fetchall()
    return {"slots": SLOT_LIMITS, "total_slots": 25, "credentials": [credential_out(r) for r in rows]}


def upsert_credential(
    conn: sqlite3.Connection,
    settings: Settings,
    user_id: str,
    slot: int,
    provider: str,
    api_key: str | None,
    model: str | None,
    label: str | None,
    is_active: bool | None,
    enabled: bool | None,
    actor: str = "user",
) -> dict:
    kind = slot_kind(slot)
    provider = provider.strip().lower()
    if provider not in PROVIDERS:
        raise CredentialError("Provider must be groq, inworld or tavily.", 422)
    now = _now()
    now_iso = _iso(now)
    row = conn.execute(
        "SELECT * FROM api_credentials WHERE user_id = ? AND slot_number = ?", (user_id, slot)
    ).fetchone()
    vault = SecretVault(settings)

    if row is None:
        if not api_key or len(api_key.strip()) < 8:
            raise CredentialError("An API key with at least 8 characters is required for a new slot.", 422)
        if len(api_key.strip()) > 512:
            raise CredentialError("API key is too long.", 422)
        if label and len(label) > 60:
            raise CredentialError("Label is too long.", 422)
        clean_key = api_key.strip()
        resolved_model = (model or "").strip() or DEFAULT_MODELS[provider]
        if resolved_model is None and provider == "tavily":
            resolved_model = ""
        existing = conn.execute(
            "SELECT COUNT(*) AS c FROM api_credentials WHERE user_id = ? AND provider = ? AND is_active = 1 AND enabled = 1",
            (user_id, provider),
        ).fetchone()["c"]
        make_active = bool(is_active) if is_active is not None else existing == 0
        if kind == "reserved" and make_active:
            raise CredentialError("Reserved slots cannot be active. Use a primary or emergency slot.", 422)
        if make_active and existing > 0:
            conn.execute(
                "UPDATE api_credentials SET is_active = 0, updated_at = ? WHERE user_id = ? AND provider = ? AND slot_number != ?",
                (now_iso, user_id, provider, slot),
            )
        cred_id = str(uuid.uuid4())
        conn.execute(
            """
            INSERT INTO api_credentials(
                id, user_id, slot_number, kind, provider, model, label, encrypted_key, key_hint,
                is_active, enabled, status, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'untested', ?, ?)
            """,
            (
                cred_id, user_id, slot, kind, provider, resolved_model, (label or "").strip() or None,
                vault.encrypt(clean_key), key_hint(clean_key), int(make_active),
                1 if enabled is None else int(enabled), now_iso, now_iso,
            ),
        )
    else:
        updates: list[str] = []
        params: list[Any] = []
        if provider != row["provider"]:
            raise CredentialError("The provider of an existing slot cannot be changed. Delete it first.", 422)
        if api_key is not None and api_key.strip():
            clean_key = api_key.strip()
            if len(clean_key) < 8 or len(clean_key) > 512:
                raise CredentialError("API key length is invalid.", 422)
            updates += ["encrypted_key = ?", "key_hint = ?", "status = 'untested'", "last_error = NULL", "rate_limited_until = NULL"]
            params += [vault.encrypt(clean_key), key_hint(clean_key)]
        if model is not None:
            updates.append("model = ?")
            params.append(model.strip() or DEFAULT_MODELS[provider] or "")
        if label is not None:
            if len(label) > 60:
                raise CredentialError("Label is too long.", 422)
            updates.append("label = ?")
            params.append(label.strip() or None)
        if enabled is not None:
            updates.append("enabled = ?")
            params.append(int(enabled))
        make_active = bool(is_active) if is_active is not None else bool(row["is_active"])
        if kind == "reserved" and make_active:
            raise CredentialError("Reserved slots cannot be active. Use a primary or emergency slot.", 422)
        if make_active and (enabled is None or enabled or row["enabled"]):
            conn.execute(
                "UPDATE api_credentials SET is_active = 0, updated_at = ? WHERE user_id = ? AND provider = ? AND slot_number != ?",
                (now_iso, user_id, provider, slot),
            )
        if is_active is not None or (enabled is False):
            updates.append("is_active = ?")
            params.append(int(make_active and (enabled if enabled is not None else bool(row["enabled"]))))
        updates.append("updated_at = ?")
        params.append(now_iso)
        conn.execute(
            f"UPDATE api_credentials SET {', '.join(updates)} WHERE id = ?", (*params, row["id"])
        )

    conn.execute(
        "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, ?, ?, 1, ?, ?)",
        (str(uuid.uuid4()), user_id, actor, "credential.upsert", json.dumps({"slot": slot, "provider": provider}), now_iso),
    )
    updated = conn.execute(
        "SELECT * FROM api_credentials WHERE user_id = ? AND slot_number = ?", (user_id, slot)
    ).fetchone()
    return credential_out(updated)


def delete_credential(conn: sqlite3.Connection, user_id: str, slot: int) -> None:
    slot_kind(slot)
    row = conn.execute(
        "SELECT id, provider FROM api_credentials WHERE user_id = ? AND slot_number = ?", (user_id, slot)
    ).fetchone()
    if row is None:
        raise CredentialError("No credential exists in that slot.", 404)
    conn.execute("DELETE FROM api_credentials WHERE id = ?", (row["id"],))
    conn.execute(
        "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'user', 'credential.delete', 1, ?, ?)",
        (str(uuid.uuid4()), user_id, json.dumps({"slot": slot, "provider": row["provider"]}), _iso(_now())),
    )


def _record_health(conn: sqlite3.Connection, user_id: str, cred_id: str, status: str, error: str | None = None, cooldown_seconds: int = 0) -> None:
    now = _now()
    until = _iso(now + timedelta(seconds=cooldown_seconds)) if cooldown_seconds else None
    conn.execute(
        "UPDATE api_credentials SET status = ?, last_error = ?, last_tested_at = ?, rate_limited_until = COALESCE(?, rate_limited_until), updated_at = ? WHERE id = ? AND user_id = ?",
        (status, error[:300] if error else None, _iso(now), until, _iso(now), cred_id, user_id),
    )


def _groq_key_id(conn: sqlite3.Connection, slot: int) -> str:
    return f"slot {slot}"


def test_credential(conn: sqlite3.Connection, settings: Settings, user_id: str, slot: int, http_client: httpx.Client | None = None) -> dict:
    """Call the provider with the stored key. Only a sanitized status is recorded."""
    slot_kind(slot)
    row = conn.execute(
        "SELECT * FROM api_credentials WHERE user_id = ? AND slot_number = ?", (user_id, slot)
    ).fetchone()
    if row is None:
        raise CredentialError("No credential exists in that slot.", 404)
    key = SecretVault(settings).decrypt(row["encrypted_key"])
    provider = row["provider"]
    client = http_client or httpx.Client(timeout=15)
    close_client = http_client is None
    try:
        if provider == "groq":
            response = client.get(f"{settings.groq_base_url}/models", headers={"Authorization": f"Bearer {key}"})
            ok = response.status_code == 200
        elif provider == "inworld":
            response = client.post(
                "https://api.inworld.ai/tts/v1/voice",
                headers={"Authorization": f"Basic {key}", "Content-Type": "application/json"},
                json={
                    "text": "Hello from AURA.",
                    "voiceId": settings.inworld_voice,
                    "modelId": row["model"] or settings.inworld_model,
                    "audioConfig": {"audioEncoding": "MP3", "sampleRateHertz": 24000},
                },
            )
            ok = response.status_code == 200 and bool(response.json().get("audioContent"))
        else:
            response = client.post(
                "https://api.tavily.com/search",
                headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
                json={"query": "AURA health check", "max_results": 1},
            )
            ok = response.status_code == 200
        if ok:
            _record_health(conn, user_id, row["id"], "healthy")
        elif response.status_code in (401, 403):
            _record_health(conn, user_id, row["id"], "invalid", "Authentication failed. Check the API key.")
        elif response.status_code == 429:
            _record_health(conn, user_id, row["id"], "rate_limited", "Provider rate limit reached. Try again later.", 60)
        else:
            _record_health(conn, user_id, row["id"], "error", f"Provider returned HTTP {response.status_code}.")
    except httpx.HTTPError:
        _record_health(conn, user_id, row["id"], "error", "Could not reach the provider. Check your connection.")
    finally:
        if close_client:
            client.close()
    updated = conn.execute("SELECT * FROM api_credentials WHERE id = ?", (row["id"],)).fetchone()
    return credential_out(updated)


def resolve_credential(
    conn: sqlite3.Connection, settings: Settings, user_id: str, provider: str
) -> ResolvedCredential | None:
    """Return the explicitly active credential for a provider, or an env fallback for Groq."""
    row = conn.execute(
        "SELECT * FROM api_credentials WHERE user_id = ? AND provider = ? AND is_active = 1 AND enabled = 1 ORDER BY slot_number LIMIT 1",
        (user_id, provider),
    ).fetchone()
    if row is not None:
        now = _now()
        if row["rate_limited_until"] and row["rate_limited_until"] > _iso(now):
            raise CredentialBusy(
                "The active credential is cooling down after a rate limit. Try again shortly.", row["rate_limited_until"]
            )
        if row["status"] == "invalid":
            raise CredentialError("The active credential is marked invalid. Test or replace it in Settings.", 401)
        key = SecretVault(settings).decrypt(row["encrypted_key"])
        return ResolvedCredential(
            api_key=key, provider=provider, model=row["model"] or DEFAULT_MODELS[provider],
            source="vault", credential_id=row["id"], slot_number=row["slot_number"],
        )
    if provider == "groq" and settings.groq_api_key:
        return ResolvedCredential(api_key=settings.groq_api_key, provider="groq", model=settings.groq_model, source="server")
    return None


def record_runtime_health(conn: sqlite3.Connection, credential_id: str | None, kind: str, detail: str | None = None) -> None:
    """Update health after a real LLM call. kind: healthy, invalid, rate_limited, error."""
    if not credential_id:
        return
    now = _now()
    if kind == "healthy":
        conn.execute(
            "UPDATE api_credentials SET status = 'healthy', last_error = NULL, last_tested_at = ?, updated_at = ? WHERE id = ?",
            (_iso(now), _iso(now), credential_id),
        )
    elif kind == "invalid":
        conn.execute(
            "UPDATE api_credentials SET status = 'invalid', last_error = ?, last_tested_at = ?, updated_at = ? WHERE id = ?",
            ("Authentication failed. Check the API key.", _iso(now), _iso(now), credential_id),
        )
    elif kind == "rate_limited":
        until = _iso(now + timedelta(seconds=30))
        conn.execute(
            "UPDATE api_credentials SET status = 'rate_limited', last_error = ?, last_tested_at = ?, rate_limited_until = ?, updated_at = ? WHERE id = ?",
            ("Rate limit reached. Non-urgent requests wait.", _iso(now), until, _iso(now), credential_id),
        )
    else:
        conn.execute(
            "UPDATE api_credentials SET status = 'error', last_error = ?, last_tested_at = ?, updated_at = ? WHERE id = ?",
            ((detail or "Temporary provider error.")[:300], _iso(now), _iso(now), credential_id),
        )
