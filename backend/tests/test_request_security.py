import json
import secrets as pysecrets
import time
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.security import rate_limit
from app.security.requests import (
    b64url,
    decrypt_body,
    decrypt_response,
    encrypt_body,
    encrypt_response,
    sign_request,
)

ROOT = Path(__file__).resolve().parents[2]
SECRET = "test-client-secret-for-aura-request-security-123456"


@pytest.fixture
def secured(tmp_path):
    rate_limit._auth_limiter._hits.clear()
    rate_limit._limiter._hits.clear()
    settings = Settings(
        env="test",
        database_path=str(tmp_path / "secure.db"),
        data_dir=str(ROOT / "data"),
        jwt_secret="test-jwt-secret-not-for-production",
        vault_passphrase="test-vault-passphrase",
        access_token_minutes=60,
        client_secret=SECRET,
    )
    app = create_app(settings)
    with TestClient(app) as client:
        client.app_settings = settings
        yield client


def signed_call(
    client, method, path, *, body=None, auth_token=None, secret=SECRET, encrypt=True,
    accept_encrypted=True, timestamp=None, nonce=None, tamper=False,
):
    raw = json.dumps(body).encode("utf-8") if body is not None else b""
    ts = str(int(timestamp if timestamp is not None else time.time()))
    n = nonce or b64url(pysecrets.token_bytes(16))
    headers = {}
    if auth_token:
        headers["Authorization"] = f"Bearer {auth_token}"
    if encrypt:
        payload = encrypt_body(secret, method, path, ts, n, raw)
        headers["X-Aura-Encrypted"] = "1"
    else:
        payload = raw
        if body is not None:
            headers["Content-Type"] = "application/json"
    headers["X-Aura-Timestamp"] = ts
    headers["X-Aura-Nonce"] = n
    headers["X-Aura-Signature"] = sign_request(secret, method, path, ts, n, payload)
    if accept_encrypted:
        headers["X-Aura-Accept-Encrypted"] = "1"
    if tamper and payload:
        payload = payload[:-1] + bytes([payload[-1] ^ 0xFF])
        headers["Content-Type"] = "application/octet-stream"
    response = client.request(method, path, content=payload if payload else None, headers=headers)
    return response, ts, n


def response_json(response, method, path, ts, nonce):
    assert response.headers.get("x-aura-encrypted") == "1"
    plain = decrypt_response(SECRET, method, path, ts, nonce, response.content)
    return json.loads(plain.decode("utf-8"))


def test_unsigned_api_is_rejected_and_health_is_open(secured):
    client = secured
    assert client.get("/health").status_code == 200
    blocked = client.post(
        "/api/v1/auth/register",
        json={"email": "keyless@example.com", "password": "AuraPass123!", "name": "Keyless"},
    )
    assert blocked.status_code == 401
    assert "access key" in blocked.json()["detail"].lower()


def test_signed_and_encrypted_request_roundtrip(secured):
    client = secured
    path = "/api/v1/auth/register"
    response, ts, nonce = signed_call(
        client, "POST", path,
        body={"email": "secure@example.com", "password": "AuraPass123!", "name": "Secure"},
    )
    assert response.status_code == 201, response.text
    assert response.headers["content-type"] == "application/octet-stream"
    body = response_json(response, "POST", path, ts, nonce)
    token = body["access_token"]
    assert body["user"]["email"] == "secure@example.com"

    profile_path = "/api/v1/profile"
    profile_response, ts2, nonce2 = signed_call(client, "GET", profile_path, auth_token=token)
    assert profile_response.status_code == 200
    profile = response_json(profile_response, "GET", profile_path, ts2, nonce2)
    assert profile["email"] == "secure@example.com"
    assert json.loads(decrypt_response(SECRET, "GET", profile_path, ts2, nonce2, profile_response.content)) == profile


def test_signed_only_request_works_when_client_does_not_use_envelope(secured):
    client = secured
    path = "/api/v1/auth/register"
    response, _, _ = signed_call(
        client, "POST", path,
        body={"email": "plain@example.com", "password": "AuraPass123!", "name": "Plain"},
        encrypt=False, accept_encrypted=False,
    )
    assert response.status_code == 201, response.text
    assert response.headers.get("x-aura-encrypted") is None
    assert response.json()["user"]["email"] == "plain@example.com"


def test_bad_signature_wrong_key_stale_time_and_replay_are_rejected(secured):
    client = secured
    register_path = "/api/v1/auth/register"
    body = {"email": "guard@example.com", "password": "AuraPass123!", "name": "Guard"}

    tampered, _, _ = signed_call(client, "POST", register_path, body=body, tamper=True)
    assert tampered.status_code == 401

    wrong_key, _, _ = signed_call(client, "POST", register_path, body=body, secret="wrong-secret-" + "x" * 30)
    assert wrong_key.status_code == 401

    stale, _, _ = signed_call(client, "POST", register_path, body=body, timestamp=time.time() - 3600)
    assert stale.status_code == 401

    linux = b64url(pysecrets.token_bytes(16))
    first, _, _ = signed_call(client, "GET", "/api/v1/food/search", nonce=linux)
    assert first.status_code == 401  # no auth token, but the request itself was accepted as signed
    replay, _, _ = signed_call(client, "GET", "/api/v1/food/search", nonce=linux)
    assert replay.status_code == 401
    assert "already used" in replay.json()["detail"].lower()


def test_encryption_helpers_bind_method_path_and_nonce():
    raw = b'{"hello":"world"}'
    ts = "1700000000"
    nonce = b64url(pysecrets.token_bytes(16))
    envelope = encrypt_body(SECRET, "POST", "/api/v1/assistant/message", ts, nonce, raw)
    assert decrypt_body(SECRET, "POST", "/api/v1/assistant/message", ts, nonce, envelope) == raw
    with pytest.raises(Exception):
        decrypt_body(SECRET, "POST", "/api/v1/profile", ts, nonce, envelope)
    with pytest.raises(Exception):
        decrypt_body(SECRET, "POST", "/api/v1/assistant/message", ts, nonce + "x", envelope)
    with pytest.raises(Exception):
        decrypt_body(SECRET, "POST", "/api/v1/assistant/message", ts, nonce, envelope[:-1] + b"\x00")

    sealed = encrypt_response(SECRET, "GET", "/api/v1/profile", ts, nonce, raw)
    assert decrypt_response(SECRET, "GET", "/api/v1/profile", ts, nonce, sealed) == raw
    with pytest.raises(Exception):
        decrypt_response(SECRET, "POST", "/api/v1/profile", ts, nonce, sealed)


def test_multi_intent_message_is_orchestrated_to_multiple_specialists(secured):
    client = secured
    register_path = "/api/v1/auth/register"
    reg, ts, nonce = signed_call(
        client, "POST", register_path,
        body={"email": "multi@example.com", "password": "AuraPass123!", "name": "Multi"},
    )
    token = response_json(reg, "POST", register_path, ts, nonce)["access_token"]

    message_path = "/api/v1/assistant/message"
    response, ts2, nonce2 = signed_call(
        client, "POST", message_path, auth_token=token,
        body={"message": "I drank 500 ml water and studied Python for 2 hours", "idempotency_key": "multi-1"},
    )
    assert response.status_code == 200, response.text
    body = response_json(response, "POST", message_path, ts2, nonce2)
    tools = {action["tool"] for action in body["actions"]}
    assert {"log_water", "log_study_session"} <= tools
    assert all(action["ok"] for action in body["actions"])
    assert "water" in body["reply"].lower() and "python" in body["reply"].lower()
    assert {"hydration_agent", "learning_agent"} <= set(body["orchestration"]["agents"])

    import sqlite3

    conn = sqlite3.connect(client.app_settings.database_path)
    assert conn.execute("SELECT COUNT(*) FROM water_logs").fetchone()[0] == 1
    assert conn.execute("SELECT COUNT(*) FROM learning_sessions").fetchone()[0] == 1
    conn.close()


def test_serverless_defaults_and_production_guard(tmp_path, monkeypatch):
    for name in ("VERCEL", "VERCEL_ENV", "AURA_SERVERLESS", "AURA_DATABASE_PATH", "AURA_CLIENT_SECRET", "AURA_JWT_SECRET", "AURA_VAULT_PASSPHRASE"):
        monkeypatch.delenv(name, raising=False)
    from app import config as config_module

    monkeypatch.setattr(config_module, "load_env_files", lambda: None)
    monkeypatch.setenv("VERCEL", "1")
    monkeypatch.setenv("AURA_ENV", "production")
    monkeypatch.setenv("AURA_DATA_DIR", str(ROOT / "data"))
    with pytest.raises(RuntimeError):
        Settings.from_env().validate_for_startup()

    monkeypatch.setenv("AURA_JWT_SECRET", "x" * 40)
    monkeypatch.setenv("AURA_VAULT_PASSPHRASE", "y" * 40)
    monkeypatch.setenv("AURA_CLIENT_SECRET", "z" * 40)
    settings = Settings.from_env()
    assert settings.serverless is True
    assert settings.database_path.replace("\\", "/").endswith("/tmp/aura.db")
    assert settings.client_secret == "z" * 40
    settings.validate_for_startup()
