import sqlite3
import uuid
from datetime import datetime, timezone

from tests.conftest import register


def test_health_endpoint(aura):
    client, _ = aura
    response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert body["database"] == "ok"
    assert body["service"] == "aura-backend"
    assert response.headers["X-Content-Type-Options"] == "nosniff"


def test_register_login_and_profile(aura):
    client, _ = aura
    auth = register(client)
    me = client.get("/api/v1/auth/me", headers=auth["headers"])
    assert me.status_code == 200
    assert me.json()["email"] == "alex@example.com"
    assert "password" not in me.text

    duplicate = client.post(
        "/api/v1/auth/register",
        json={"email": "ALEX@example.com", "password": "AuraPass123!", "name": "Other"},
    )
    assert duplicate.status_code == 409

    bad_login = client.post("/api/v1/auth/login", json={"email": "alex@example.com", "password": "wrong-password"})
    assert bad_login.status_code == 401

    login = client.post("/api/v1/auth/login", json={"email": "alex@example.com", "password": "AuraPass123!"})
    assert login.status_code == 200
    assert login.json()["user"]["id"] == auth["user"]["id"]


def test_short_password_and_invalid_email_rejected(aura):
    client, _ = aura
    short = client.post("/api/v1/auth/register", json={"email": "a@b.co", "password": "short", "name": "A"})
    assert short.status_code == 422
    bad_email = client.post("/api/v1/auth/register", json={"email": "not-an-email", "password": "longenough1", "name": "A"})
    assert bad_email.status_code == 422


def test_unauthenticated_access_blocked(aura):
    client, _ = aura
    for path in ["/api/v1/auth/me", "/api/v1/food/search?q=idli", "/api/v1/wellness/summary", "/api/v1/credentials"]:
        assert client.get(path).status_code == 401, path


def test_user_data_isolation(aura):
    client, settings = aura
    first = register(client, email="one@example.com", name="One")
    second = register(client, email="two@example.com", name="Two")

    water = client.post(
        "/api/v1/sync/push", headers=first["headers"],
        json={"items": [{"table": "water_logs", "client_id": "client-water-0001",
                         "data": {"amount_ml": 450, "logged_at": datetime.now(timezone.utc).isoformat()}}]},
    )
    assert water.status_code == 200
    assert water.json()["synced"] == 1

    first_summary = client.get("/api/v1/wellness/summary?tz_offset_minutes=0", headers=first["headers"]).json()
    second_summary = client.get("/api/v1/wellness/summary?tz_offset_minutes=0", headers=second["headers"]).json()
    assert first_summary["hydration"]["total_ml"] == 450
    assert second_summary["hydration"]["total_ml"] == 0

    # A forged token signed with another secret must fail.
    import jwt
    forged = jwt.encode({"sub": first["user"]["id"], "typ": "access", "exp": 9999999999}, "wrong-secret", algorithm="HS256")
    assert client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {forged}"}).status_code == 401


def test_credentials_are_encrypted_and_never_returned(aura):
    client, settings = aura
    auth = register(client)
    secret = "gsk_live_supersecret_abcdef123456"

    listing = client.get("/api/v1/credentials", headers=auth["headers"]).json()
    assert listing["total_slots"] == 25
    assert listing["slots"] == {"primary": 15, "emergency": 5, "reserved": 5}
    assert listing["credentials"] == []

    saved = client.put(
        "/api/v1/credentials/1", headers=auth["headers"],
        json={"provider": "groq", "api_key": secret, "label": "Personal Groq"},
    )
    assert saved.status_code == 200, saved.text
    body = saved.json()
    assert body["is_active"] is True
    assert body["model"] == "openai/gpt-oss-120b"
    assert body["hint"] == "••••3456"
    assert secret not in saved.text

    # Second primary slot is stored but does not become active automatically.
    second = client.put(
        "/api/v1/credentials/2", headers=auth["headers"],
        json={"provider": "groq", "api_key": "gsk_second_secret_key_999999"},
    )
    assert second.status_code == 200
    assert second.json()["is_active"] is False

    # Reserved slots can be stored but never activated.
    reserved = client.put(
        "/api/v1/credentials/21", headers=auth["headers"],
        json={"provider": "groq", "api_key": "gsk_reserved_key_000000", "is_active": True},
    )
    assert reserved.status_code == 422

    # Explicitly activating another primary deactivates the first. No automatic key rotation.
    activated = client.put(
        "/api/v1/credentials/2", headers=auth["headers"],
        json={"provider": "groq", "api_key": "gsk_second_secret_key_999999", "is_active": True},
    )
    assert activated.status_code == 200
    creds = client.get("/api/v1/credentials", headers=auth["headers"]).json()["credentials"]
    active = [c for c in creds if c["is_active"]]
    assert len(active) == 1 and active[0]["slot"] == 2

    # At rest the key is encrypted.
    conn = sqlite3.connect(settings.database_path)
    stored = conn.execute("SELECT encrypted_key FROM api_credentials WHERE slot_number = 1").fetchone()[0]
    conn.close()
    assert secret not in stored
    assert stored.startswith("gAAAA")

    # Export includes metadata only, never secrets.
    export = client.get("/api/v1/account/export", headers=auth["headers"])
    assert export.status_code == 200
    assert secret not in export.text
    assert "gsk_second_secret_key_999999" not in export.text
    assert "password_hash" not in export.text

    # Delete removes the credential.
    deleted = client.delete("/api/v1/credentials/1", headers=auth["headers"])
    assert deleted.status_code == 200
    remaining = client.get("/api/v1/credentials", headers=auth["headers"]).json()["credentials"]
    assert all(c["slot"] != 1 for c in remaining)


def test_credential_slot_limits(aura):
    client, _ = aura
    auth = register(client)
    assert client.put("/api/v1/credentials/26", headers=auth["headers"],
                      json={"provider": "groq", "api_key": "gsk_1234567890abcdef"}).status_code == 422
    assert client.put("/api/v1/credentials/0", headers=auth["headers"],
                      json={"provider": "groq", "api_key": "gsk_1234567890abcdef"}).status_code == 422
    assert client.put("/api/v1/credentials/3", headers=auth["headers"],
                      json={"provider": "unknown", "api_key": "gsk_1234567890abcdef"}).status_code == 422
    no_key = client.put("/api/v1/credentials/3", headers=auth["headers"], json={"provider": "groq"})
    assert no_key.status_code == 422


def test_tts_requires_server_key(aura):
    client, _ = aura
    auth = register(client)
    response = client.post("/api/v1/voice/tts", headers=auth["headers"], json={"text": "Hello"})
    assert response.status_code == 503
    assert response.json()["detail"]["code"] == "tts_not_configured"
    assert "INWORLD" not in response.text.upper()
