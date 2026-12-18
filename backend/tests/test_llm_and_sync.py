import sqlite3
from datetime import datetime, timezone

from app.llm.groq_client import GroqError
from tests.conftest import register


class FakeGroq:
    def __init__(self, payload=None, error=None):
        self.payload = payload
        self.error = error
        self.calls = []

    def complete_json(self, credential, system_prompt, history, user_message):
        self.calls.append({"credential": credential, "system": system_prompt, "history": history, "message": user_message})
        if self.error:
            raise self.error
        return self.payload


def add_groq_key(client, auth):
    response = client.put(
        "/api/v1/credentials/1", headers=auth["headers"],
        json={"provider": "groq", "api_key": "gsk_fake_key_for_tests_123456"},
    )
    assert response.status_code == 200


def test_llm_path_executes_validated_tool(aura):
    client, _ = aura
    auth = register(client)
    add_groq_key(client, auth)
    fake = FakeGroq({"reply": "Done, I logged your water.", "actions": [{"tool": "log_water", "args": {"amount_ml": 250}}]})
    client.app_instance.state.supervisor.groq = fake

    response = client.post(
        "/api/v1/assistant/message", headers=auth["headers"],
        json={"message": "Please log 250 ml water", "idempotency_key": "llm-1"},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["mode"] == "llm"
    assert body["model"] == "openai/gpt-oss-120b"
    assert body["actions"][0]["ok"] is True
    assert body["actions"][0]["tool"] == "log_water"
    assert "Done" in body["reply"]
    assert fake.calls and fake.calls[0]["credential"].source == "vault"
    system_prompt = fake.calls[0]["system"]
    assert "openai/gpt-oss-120b" not in system_prompt  # model is not hard-coded into the prompt
    assert "log_water" in system_prompt and "Never invent a tool" in system_prompt


def test_llm_unknown_tool_and_bad_args_are_rejected(aura):
    client, settings = aura
    auth = register(client)
    add_groq_key(client, auth)
    fake = FakeGroq({
        "reply": "Trying a few things.",
        "actions": [
            {"tool": "shell_exec", "args": {"command": "rm -rf /"}},
            {"tool": "log_water", "args": {"amount_ml": 99999}},
            {"tool": "log_water", "args": {"amount_ml": 300}},
        ],
    })
    client.app_instance.state.supervisor.groq = fake
    body = client.post(
        "/api/v1/assistant/message", headers=auth["headers"], json={"message": "do stuff", "idempotency_key": "llm-2"},
    ).json()
    assert body["mode"] == "llm"
    assert body["actions"][0]["error"] == "unknown_tool"
    assert body["actions"][1]["error"] == "invalid_arguments"
    assert body["actions"][2]["ok"] is True
    assert "shell_exec" not in {row[0] for row in sqlite3.connect(settings.database_path).execute("SELECT tool_name FROM tool_executions")}
    conn = sqlite3.connect(settings.database_path)
    assert conn.execute("SELECT COUNT(*) FROM water_logs").fetchone()[0] == 1
    assert conn.execute("SELECT COUNT(*) FROM audit_logs WHERE action = 'tool.denied' AND allowed = 0").fetchone()[0] == 2
    conn.close()


def test_permission_denied_blocks_tool(aura):
    client, settings = aura
    auth = register(client)
    add_groq_key(client, auth)
    conn = sqlite3.connect(settings.database_path)
    conn.execute(
        "INSERT INTO agent_permissions(user_id, agent_name, tool_name, allowed, updated_at) VALUES (?, 'hydration_agent', 'log_water', 0, ?)",
        (auth["user"]["id"], datetime.now(timezone.utc).isoformat()),
    )
    conn.commit()
    conn.close()
    body = client.post(
        "/api/v1/assistant/message", headers=auth["headers"], json={"message": "I drank 500 ml water"},
    ).json()
    assert body["actions"][0]["ok"] is False
    assert body["actions"][0]["error"] == "permission_denied"
    conn = sqlite3.connect(settings.database_path)
    assert conn.execute("SELECT COUNT(*) FROM water_logs").fetchone()[0] == 0
    conn.close()


def test_llm_failure_falls_back_to_builtin_assistant(aura):
    client, _ = aura
    auth = register(client)
    add_groq_key(client, auth)
    fake = FakeGroq(error=GroqError("rate_limited", "Groq rate limit reached."))
    client.app_instance.state.supervisor.groq = fake
    body = client.post(
        "/api/v1/assistant/message", headers=auth["headers"], json={"message": "I drank 500 ml water", "idempotency_key": "llm-3"},
    ).json()
    assert body["mode"] == "local"
    assert body["actions"][0]["ok"] is True
    assert "rate limited" in body["notice"].lower()
    row = sqlite3.connect(client.app_instance.state.settings.database_path).execute(
        "SELECT status, rate_limited_until FROM api_credentials WHERE slot_number = 1"
    ).fetchone()
    assert row[0] == "rate_limited" and row[1] is not None


def test_sync_push_idempotent_upsert_and_account_delete(aura):
    client, settings = aura
    auth = register(client)
    now = datetime.now(timezone.utc).isoformat()
    payload = {
        "items": [
            {"table": "water_logs", "client_id": "client-water-1234", "data": {"amount_ml": 300, "logged_at": now}},
            {"table": "tasks", "client_id": "client-task-1234", "data": {"title": "Revise notes", "status": "pending"}},
            {"table": "food_logs", "client_id": "client-food-bad", "data": {"food_name": "Idli", "calories": -50, "logged_at": now}},
        ]
    }
    first = client.post("/api/v1/sync/push", headers=auth["headers"], json=payload)
    assert first.status_code == 200
    body = first.json()
    assert body["synced"] == 2 and body["rejected"] == 1
    rejected = [r for r in body["results"] if r["status"] == "rejected"][0]
    assert rejected["reason"] == "invalid_data"

    # Push again with task completed: update in place, no duplicate.
    payload["items"] = [payload["items"][1]]
    payload["items"][0]["data"] = {"title": "Revise notes", "status": "done", "completed_at": now}
    second = client.post("/api/v1/sync/push", headers=auth["headers"], json=payload).json()
    assert second["results"][0]["result"] == "updated"

    summary = client.get("/api/v1/wellness/summary?tz_offset_minutes=0", headers=auth["headers"]).json()
    assert summary["hydration"]["total_ml"] == 300
    assert summary["tasks"]["completed_today"] == 1
    assert summary["tasks"]["pending"] == 0

    # Sync rejects non-whitelisted tables.
    bad_table = client.post(
        "/api/v1/sync/push", headers=auth["headers"],
        json={"items": [{"table": "users", "client_id": "client-evil-1234", "data": {"email": "x@y.z"}}]},
    )
    assert bad_table.status_code == 422

    export = client.get("/api/v1/account/export", headers=auth["headers"])
    assert export.status_code == 200
    exported = export.json()
    assert len(exported["data"]["water_logs"]) == 1
    assert "user_id" in exported["data"]["water_logs"][0]

    wrong = client.request("DELETE", "/api/v1/account", headers=auth["headers"], json={"password": "not-my-password"})
    assert wrong.status_code == 403
    deleted = client.request("DELETE", "/api/v1/account", headers=auth["headers"], json={"password": "AuraPass123!"})
    assert deleted.status_code == 200
    assert client.post("/api/v1/auth/login", json={"email": "alex@example.com", "password": "AuraPass123!"}).status_code == 401
    conn = sqlite3.connect(settings.database_path)
    assert conn.execute("SELECT COUNT(*) FROM water_logs").fetchone()[0] == 0
    conn.close()


def test_migrations_are_idempotent(aura):
    _, settings = aura
    from app.database.migrations import run_migrations
    assert run_migrations(settings) == []
    conn = sqlite3.connect(settings.database_path)
    tables = {row[0] for row in conn.execute("SELECT name FROM sqlite_master WHERE type = 'table'")}
    expected = {
        "users", "user_preferences", "consents", "api_credentials", "agent_registry", "agent_permissions",
        "conversation_sessions", "conversation_messages", "memory_records", "learning_goals", "learning_sessions",
        "learning_tasks", "courses", "food_items", "food_recipes", "food_recipe_ingredients", "food_logs",
        "restaurants", "water_logs", "hydration_preferences", "exercise_logs", "sleep_logs", "health_observations",
        "daily_schedules", "tasks", "reminders", "notification_preferences", "research_sessions", "travel_logs",
        "analytics_snapshots", "audit_logs", "sync_queue", "sync_receipts", "tool_executions", "research_cache",
    }
    assert expected.issubset(tables)
    assert conn.execute("SELECT COUNT(*) FROM food_items").fetchone()[0] >= 60
    assert conn.execute("SELECT COUNT(*) FROM agent_registry").fetchone()[0] >= 10
    conn.close()
