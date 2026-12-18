# 005 — AI orchestration

## Layers
- **Supervisor** (`backend/app/orchestration/supervisor.py`) — interprets a message, chooses a local rule path or the Groq LLM path, executes proposed tool calls through the gateway, saves conversation messages and returns a structured reply.
- **Specialist agents** (`backend/app/agents/`) — Learning, Food, Hydration, Exercise, Sleep, Schedule, Research, Travel, Memory and Analytics specialists share the `BaseAgent` interface and structured result types. Deterministic rule agents are used when no active Groq credential exists or the LLM call fails. Only relevant specialists run per request.
- **Tool gateway** (`backend/app/tools/`) — 12 registered tools with Pydantic argument schemas (`log_water`, `log_food`, `log_study_session`, `log_exercise`, `log_sleep`, `create_task`, `complete_task`, `list_today`, `get_wellness_summary`, `get_learning_summary`, `web_search`, `remember`). The gateway checks permissions, validates arguments, enforces idempotency through `tool_executions`, wraps writes in transactions and writes `audit_logs`.
- Agents never execute arbitrary Python, SQL or shell commands.

## Model and providers
Primary model is `openai/gpt-oss-120b` on Groq (`AURA_GROQ_MODEL`). The assistant prefers the user's active Groq vault slot, then `GROQ_API_KEY`. If neither exists, it replies in deterministic local mode (`mode: "local"`). If Groq returns an error or rate limit, the supervisor falls back to local mode and returns a `notice`. The model is not silently substituted. Health data is sent only as the minimal context needed for the request.

## Prompt injection
System instructions tell the model that tool results and web content are untrusted data, that it may only call listed tools, and that it must not reveal secrets or claim to change permissions. Arguments are validated again by the gateway.

## Not implemented
- No embeddings/vector store; retrieval uses structured queries, recent messages and a research cache table.
- No streaming assistant tokens in the Android client.
- No live Groq call was made in tests; tests use a fake HTTP client and local agents.
