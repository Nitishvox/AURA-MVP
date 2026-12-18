import base64
import os
import sqlite3
from datetime import datetime, timezone

import pytest

from app import config as config_module
from app.config import REPO_ROOT, Settings, load_env_file
from app.voice.tts import TTSError, prepare_speech_text, synthesize_speech
from tests.conftest import register


def test_profile_is_saved_and_restored(aura):
    client, settings = aura
    auth = register(client, name="Alex")

    defaults = client.get("/api/v1/profile", headers=auth["headers"])
    assert defaults.status_code == 200
    body = defaults.json()
    assert body["name"] == "Alex"
    assert body["theme"] == "dark"
    assert body["locale"] == "en-IN"
    assert body["onboarded"] is False
    assert body["timezone"] == "Asia/Kolkata"

    updated = client.put(
        "/api/v1/profile", headers=auth["headers"],
        json={"name": "  Nitish   M ", "theme": "light", "onboarded": True, "timezone": "Asia/Kolkata"},
    )
    assert updated.status_code == 200, updated.text
    result = updated.json()
    assert result["name"] == "Nitish M"
    assert result["theme"] == "light"
    assert result["onboarded"] is True
    assert set(result["updated_fields"]) == {"name", "theme", "onboarded", "timezone"}

    saved = client.get("/api/v1/profile", headers=auth["headers"]).json()
    assert saved["name"] == "Nitish M" and saved["theme"] == "light" and saved["onboarded"] is True

    conn = sqlite3.connect(settings.database_path)
    name = conn.execute("SELECT name FROM users WHERE id = ?", (auth["user"]["id"],)).fetchone()[0]
    prefs = conn.execute("SELECT theme, onboarded FROM user_preferences WHERE user_id = ?", (auth["user"]["id"],)).fetchone()
    conn.close()
    assert name == "Nitish M"
    assert prefs == ("light", 1)

    other = register(client, email="other@example.com", name="Other")
    assert client.get("/api/v1/profile", headers=other["headers"]).json()["name"] == "Other"
    assert client.put("/api/v1/profile", headers=auth["headers"], json={"timezone": "Mars/Olympus"}).status_code == 422
    assert client.put("/api/v1/profile", headers=auth["headers"], json={"theme": "neon"}).status_code == 422
    assert client.put("/api/v1/profile", headers=auth["headers"], json={"name": "   "}).status_code == 422
    assert client.get("/api/v1/profile").status_code == 401


def test_sync_pull_restores_pushed_and_assistant_records(aura):
    client, _ = aura
    auth = register(client)
    now = datetime.now(timezone.utc).isoformat()
    push = client.post(
        "/api/v1/sync/push", headers=auth["headers"],
        json={"items": [
            {"table": "water_logs", "client_id": "client-water-1234", "data": {"amount_ml": 300, "logged_at": now}},
            {"table": "food_logs", "client_id": "client-food-1234", "data": {
                "food_item_id": "idli", "food_name": "Idli", "meal_type": "breakfast", "quantity": 2,
                "serving_grams": 80, "calories": 78, "protein_g": 4, "carbs_g": 16, "fat_g": 0.4,
                "fibre_g": 0.8, "logged_at": now,
            }},
            {"table": "learning_sessions", "client_id": "client-study-1234", "data": {
                "subject": "Python", "topic": "loops", "duration_min": 45, "studied_at": now,
            }},
            {"table": "exercise_logs", "client_id": "client-ex-1234", "data": {
                "activity_type": "walking", "duration_min": 20, "intensity": "light", "logged_at": now,
            }},
            {"table": "sleep_logs", "client_id": "client-sleep-1234", "data": {
                "duration_min": 450, "quality": 4, "logged_at": now,
            }},
            {"table": "tasks", "client_id": "client-task-1234", "data": {
                "title": "Revise notes", "priority": "high", "status": "pending",
            }},
        ]},
    )
    assert push.status_code == 200 and push.json()["synced"] == 6
    assistant = client.post(
        "/api/v1/assistant/message", headers=auth["headers"],
        json={"message": "I drank 250 ml water", "idempotency_key": "pull-assistant-1"},
    )
    assert assistant.status_code == 200

    pulled = client.get("/api/v1/sync/pull", headers=auth["headers"])
    assert pulled.status_code == 200
    body = pulled.json()
    assert body["count"] == 7 == len(body["items"])
    by_table: dict[str, list[dict]] = {}
    for item in body["items"]:
        by_table.setdefault(item["table"], []).append(item)
    assert {item["client_id"] for item in by_table["water_logs"]} >= {"client-water-1234"}
    assert len(by_table["water_logs"]) == 2
    assistant_row = [i for i in by_table["water_logs"] if i["client_id"] != "client-water-1234"][0]
    assert assistant_row["data"]["amount_ml"] == 250
    assert assistant_row["client_id"] and len(assistant_row["client_id"]) >= 8
    assert by_table["food_logs"][0]["data"]["food_name"] == "Idli"
    assert by_table["food_logs"][0]["data"]["meal_type"] == "breakfast"
    assert by_table["learning_sessions"][0]["data"]["subject"] == "Python"
    assert by_table["exercise_logs"][0]["data"]["duration_min"] == 20
    assert by_table["sleep_logs"][0]["data"]["quality"] == 4
    assert by_table["tasks"][0]["data"]["status"] == "pending"

    other = register(client, email="other@example.com", name="Other")
    other_pull = client.get("/api/v1/sync/pull", headers=other["headers"]).json()
    assert other_pull["count"] == 0 and other_pull["items"] == []
    assert client.get("/api/v1/sync/pull").status_code == 401


def test_assistant_history_saved_and_cleared(aura):
    client, _ = aura
    auth = register(client)
    first = client.post(
        "/api/v1/assistant/message", headers=auth["headers"],
        json={"message": "I drank 300 ml water", "idempotency_key": "hist-1"},
    ).json()
    client.post(
        "/api/v1/assistant/message", headers=auth["headers"],
        json={"message": "how much water did I drink today?", "session_id": first["session_id"], "idempotency_key": "hist-2"},
    )

    history = client.get("/api/v1/assistant/history", headers=auth["headers"])
    assert history.status_code == 200
    body = history.json()
    assert body["count"] == 1
    session = body["sessions"][0]
    assert session["id"] == first["session_id"]
    assert [m["role"] for m in session["messages"]] == ["user", "assistant", "user", "assistant"]
    assert session["messages"][1]["actions"][0]["tool"] == "log_water"
    assert "300 ml" in session["messages"][1]["content"]

    other = register(client, email="other@example.com", name="Other")
    assert client.get("/api/v1/assistant/history", headers=other["headers"]).json()["count"] == 0

    cleared = client.delete("/api/v1/assistant/history", headers=auth["headers"])
    assert cleared.status_code == 200 and cleared.json()["deleted"] is True
    assert client.get("/api/v1/assistant/history", headers=auth["headers"]).json()["count"] == 0
    conn = sqlite3.connect(client.app_instance.state.settings.database_path)
    assert conn.execute("SELECT COUNT(*) FROM conversation_messages WHERE user_id = ?", (auth["user"]["id"],)).fetchone()[0] == 0
    # Clearing chat never removes logged wellness records.
    assert conn.execute("SELECT COUNT(*) FROM water_logs WHERE user_id = ?", (auth["user"]["id"],)).fetchone()[0] == 1
    conn.close()


def test_wellness_summary_saves_daily_snapshot(aura):
    client, settings = aura
    auth = register(client)
    client.post(
        "/api/v1/sync/push", headers=auth["headers"],
        json={"items": [{"table": "water_logs", "client_id": "snap-water-1234", "data": {
            "amount_ml": 500, "logged_at": datetime.now(timezone.utc).isoformat(),
        }}]},
    )
    today = client.get("/api/v1/wellness/summary?tz_offset_minutes=0", headers=auth["headers"])
    assert today.status_code == 200
    summary = today.json()
    conn = sqlite3.connect(settings.database_path)
    row = conn.execute(
        "SELECT snapshot_date, data_json FROM analytics_snapshots WHERE user_id = ?", (auth["user"]["id"],)
    ).fetchone()
    conn.close()
    assert row is not None
    assert row[0] == summary["date"]
    assert '"total_ml": 500.0' in row[1]

    client.post(
        "/api/v1/assistant/message", headers=auth["headers"],
        json={"message": "daily summary", "idempotency_key": "snap-chat-1"},
    )
    conn = sqlite3.connect(settings.database_path)
    rows = conn.execute(
        "SELECT snapshot_date FROM analytics_snapshots WHERE user_id = ?", (auth["user"]["id"],)
    ).fetchall()
    conn.close()
    # The assistant uses the user's time zone, so near midnight this can add the next local day.
    assert 1 <= len(rows) <= 2
    assert len({r[0] for r in rows}) == len(rows)


def test_speech_text_preparation_and_retry():
    assert prepare_speech_text("  **Done!**   See https://example.com/a  ") == "Done! See link"
    long_text = "First sentence is here. " * 60
    shortened = prepare_speech_text(long_text)
    assert len(shortened) <= 600
    assert shortened.endswith("…")
    assert prepare_speech_text("   ") == ""

    audio = base64.b64encode(b"fake-mp3-bytes").decode("ascii")

    class Response:
        def __init__(self, status_code=200, payload=None):
            self.status_code = status_code
            self._payload = payload or {}

        def json(self):
            return self._payload

    class FlakyClient:
        def __init__(self, responses):
            self.responses = list(responses)
            self.calls = 0

        def post(self, url, headers=None, json=None):
            self.calls += 1
            return self.responses.pop(0)

    settings = Settings(env="test", inworld_api_key="BASE64CREDENTIAL")
    flaky = FlakyClient([Response(503), Response(200, {"audioContent": audio})])
    result = synthesize_speech("Hello", settings, http_client=flaky)
    assert flaky.calls == 2 and result["audio_base64"] == audio

    rate_limited = FlakyClient([Response(429), Response(200, {"audioContent": audio})])
    with pytest.raises(TTSError, match="rate limited"):
        synthesize_speech("Hello", settings, http_client=rate_limited)
    assert rate_limited.calls == 1

    rejected = FlakyClient([Response(401), Response(200, {"audioContent": audio})])
    with pytest.raises(TTSError, match="rejected the API key"):
        synthesize_speech("Hello", settings, http_client=rejected)
    assert rejected.calls == 1


def test_tts_rejects_whitespace_text(aura):
    client, _ = aura
    auth = register(client)
    response = client.post("/api/v1/voice/tts", headers=auth["headers"], json={"text": "   "})
    assert response.status_code == 422


def test_env_file_loading_and_relative_paths(tmp_path, monkeypatch):
    env_file = tmp_path / ".env"
    env_file.write_text(
        "# comment\nAURA_TEST_NEW='quoted value'\nexport AURA_TEST_EXPORTED=plain\nAURA_TEST_KEEP=from-file\n",
        encoding="utf-8",
    )
    monkeypatch.setenv("AURA_TEST_KEEP", "from-shell")
    monkeypatch.delenv("AURA_TEST_NEW", raising=False)
    monkeypatch.delenv("AURA_TEST_EXPORTED", raising=False)
    load_env_file(env_file)
    assert os.environ["AURA_TEST_NEW"] == "quoted value"
    assert os.environ["AURA_TEST_EXPORTED"] == "plain"
    assert os.environ["AURA_TEST_KEEP"] == "from-shell"

    monkeypatch.setattr(config_module, "load_env_files", lambda: None)
    monkeypatch.setenv("AURA_DATABASE_PATH", "backend/test-path.db")
    monkeypatch.setenv("AURA_DATA_DIR", "data")
    settings = Settings.from_env()
    assert settings.database_path == str((REPO_ROOT / "backend" / "test-path.db").resolve())
    assert settings.data_dir == str((REPO_ROOT / "data").resolve())
