# Architecture overview

## Repository layout
```
android/     Kotlin + Jetpack Compose app (multi-module: app, core/*, feature/*)
backend/     FastAPI + SQLite service, SQL migrations, pytest suite
rust/        Cargo workspace: aura-core, compression, data-processing, storage-utils
data/        Food catalogue, recipes, health references, migrations placeholder
specs/       Spec-driven development documents 001–014
docs/        Run guide, architecture, security notes
infrastructure/ Deployment helper files (see backend/Dockerfile, docker-compose.yml)
scripts/     Catalog builders and module scaffolding helpers
```

## Request flow
1. Android `AuraViewModel` sends a message to `POST /api/v1/assistant/message` with a bearer token and idempotency key.
2. `Supervisor` chooses local rules (no active Groq key) or the Groq GPT-OSS-120B LLM path, proposes typed tool calls, and executes them through the Tool Gateway.
3. The gateway validates arguments, checks permissions, enforces idempotency, writes within a transaction and records audit logs.
4. The response contains `reply`, `session_id`, `mode`, `model`, `ai_configured`, `notice` and `actions`. Android mirrors successful actions into Room with `synced = 1`.
5. Manual and offline records stay `synced = 0` until `SyncManager` pushes them through `POST /api/v1/sync/push`. The server accepts only the six allow-listed log/task tables and returns per-item receipts. `SyncManager` then calls `GET /api/v1/sync/pull` and inserts any missing server records locally, so a new or cleared device restores saved logs and tasks after sign-in. Profile settings (name, theme, onboarding state) are saved with `PUT /api/v1/profile` and restored with `GET /api/v1/profile`.
6. **AI orchestration:** the supervisor understands a message, plans with the LLM (Groq) or built-in rule specialists, deduplicates tool actions across specialists (up to 3 per message, so multi-intent messages like water + study run together), executes only registered tools through the guarded gateway, then combines the results into one reply. The response includes an `orchestration` summary (`mode`, `agents`, `tools`).
7. **Request protection:** when `AURA_CLIENT_SECRET` is set, every `/api/v1/*` call must carry an AURA1 timestamp, one-time nonce and HMAC-SHA256 signature. JSON bodies and replies are sealed with AES-256-GCM. The app stores the access key in Android Keystore. `/health` stays unsigned for connectivity checks.
8. **Vercel deployment:** `api/index.py` exports the FastAPI app; `requirements.txt`, `.python-version` and `vercel.json` live at the repository root. Vercel's filesystem is temporary (`/tmp/aura.db`), so database records reset between instances until a managed database is connected. See `deploy/vercel/README.md`.

## Local-first fallback
If the user is not signed in, or the server is unreachable/errors, `LocalAssistant` parses text locally and writes to Room. This covers water, food catalogue matches, study, exercise, sleep, task add/complete and day summaries, and respects hydration restrictions. A notice is attached to the assistant message when the server failed.

## Security boundaries
- Android never holds provider API keys. It stores only the session token/email/name in Keystore-backed AES-GCM storage.
- Backend encrypts provider keys in `api_credentials` and returns masked hints only.
- TTS resolves the active Inworld vault slot first, then server env; failures fall back to device TTS.
- Health values are not written to ordinary logs; raw TTS text and voice audio are not stored.

## Known limits
The Rust crates are not yet bridged to Android. Web search uses provider adapters with caching; research needs a signed-in account and either Tavily or the DuckDuckGo HTML endpoint. No streaming, embeddings, Health Connect, hydration reminders or photo food logging exists yet.
