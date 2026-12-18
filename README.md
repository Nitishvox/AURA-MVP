# AURA — Autonomous Personal Intelligence & Life Management

A privacy-first, local-first personal assistant for Android: learning, food, hydration, movement, sleep, scheduling, research and personal analytics. This repository is an MVP that follows the supplied AURA blueprint and the specs in [`specs/`](specs/).

## What is in this repository

| Part | Stack | Status |
|---|---|---|
| Android app | Kotlin, Jetpack Compose, Room, WorkManager, Keystore | 5 tabs + 7 secondary screens, offline logging, local assistant fallback, two-way sync (push + restore), profile sync, credential vault UI, voice-to-text input + typing fallback, voice replies + TTS fallback, signed/encrypted server requests. **Builds and passed smoke runs on an Android 14 (API 34) emulator: onboarding, food logging, assistant/voice fallback, registration, sync to backend, restoring records after sign-in. Not tested on a physical device.** |
| Backend | Python, FastAPI, SQLite (raw `sqlite3` + SQL migrations), Pydantic, PyJWT, Fernet, AES-256-GCM + HMAC-SHA256 request protection | Auth, profile/preferences API, 25-slot encrypted key vault, AI supervisor orchestration (LLM or built-in specialists) with multi-intent specialist routing, controlled tool gateway, food/hydration/wellness/sleep/learning/exercise APIs, sync push + pull, assistant history API, daily analytics snapshots, Inworld TTS proxy, research, export/delete. **39 pytest tests pass; no live provider keys tested.** Ready for Vercel (see `deploy/vercel/`); serverless storage is temporary. |
| Rust workspace | Zero-dependency crates | `aura-core`, `aura-compression`, `aura-data-processing`, `aura-storage-utils`. **Tests pass; JNI/UniFFI bridge not wired yet.** |
| Data | JSON catalogues | 100 South Indian dishes (prototype estimates), 3 recipes, WHO activity and wellness safety references. |
| Docs / specs | Markdown | 14 spec documents and run/architecture/security docs. |

## Deploy the backend on Vercel

1. Generate local secrets: `python scripts/generate_vercel_secrets.py`. This writes `deploy/vercel/SECRETS.local.md` (ignored by git, never commit or share it).
2. Import this repository in Vercel with **Root Directory = repository root**. FastAPI is detected from `requirements.txt` and `api/index.py`; no build command is needed.
3. Add the environment variables from `SECRETS.local.md` in Vercel (**Settings > Environment Variables**), then deploy.
4. Check `https://<your-project>.vercel.app/health`.
5. In the app: **Settings > Server and sync**, enter the URL, paste the `AURA_CLIENT_SECRET` value in **Server access key**, tap **Save key**, then **Test connection**.

Requests are signed with HMAC-SHA256 and encrypted with AES-256-GCM using the access key. **Storage on Vercel is temporary (`/tmp/aura.db`):** accounts, synced logs, history and vault keys reset when the instance restarts. Durable storage is a later step. See [`deploy/vercel/README.md`](deploy/vercel/README.md).

## Download
- **Android app (debug APK, 9.6 MB):** [`releases/aura-0.1.0-debug.apk`](releases/aura-0.1.0-debug.apk) — direct download: <https://github.com/Nitishvox/AURA-MVP/raw/main/releases/aura-0.1.0-debug.apk>
- **Full project (ZIP):** <https://github.com/Nitishvox/AURA-MVP/archive/refs/heads/main.zip>
- **Vercel backend setup:** [`deploy/vercel/README.md`](deploy/vercel/README.md)

Install the APK on an Android 8.0+ phone or emulator. You may need to allow "Install unknown apps" for your browser or file manager. The APK is debug-signed for testing. SHA-256: `0d985e1e3bdefb0bdb652eb275e0b9f0363920574ecf4f047e07bda9a7c7eeec`.

## Quick start
- **Backend:** see [`docs/GETTING_STARTED.md`](docs/GETTING_STARTED.md). Short version:
  ```bash
  cd backend
  python -m pip install -r requirements.txt
  export AURA_JWT_SECRET="<long random secret>" AURA_VAULT_PASSPHRASE="<long random passphrase>"
  uvicorn app.main:app --host 127.0.0.1 --port 8000
  ```
  Health check: `GET http://127.0.0.1:8000/health`. The backend reads `.env` from the repo root automatically at startup; real shell variables take priority.
- **Android:** create `android/local.properties` with your SDK path, use JDK 17, then:
  ```bash
  cd android
  ./gradlew :app:assembleDebug
  ```
  APK: `android/app/build/outputs/apk/debug/app-debug.apk` (about 9.6 MB debug). A copy of this build is in [`releases/aura-0.1.0-debug.apk`](releases/aura-0.1.0-debug.apk). The emulator default server URL is `http://10.0.2.2:8000`.
- **Rust:** `cd rust && cargo test --workspace`.
- **Docker:** copy `.env.example` to `.env`, set secrets, run `docker compose up --build backend`.

## How the assistant works
- **With an active Groq key** (user vault slot or `GROQ_API_KEY`): `openai/gpt-oss-120b` proposes tool calls; the Tool Gateway validates and executes them with permissions, idempotency and audit logs. On provider failure AURA falls back to local specialists with a notice.
- **Without a key or account:** the app's built-in `LocalAssistant` handles water, food (offline catalogue), study, exercise, sleep, tasks, plans and summaries on-device. Logs are marked unsynced and pushed after sign-in.

## Honest limitations (v0.1)
Not implemented or not verified yet: live Groq/Inworld/Tavily calls, physical-device testing, microphone/voice input and audible TTS, notification delivery and reminder actions, credential vault add/test/delete through the UI, light theme, Health Connect, photo food logging, hydration reminder notifications, quiet hours enforcement, in-app reschedule/missed-task recovery, Rust JNI/UniFFI bridge, streaming audio/LLM, Compose/UI tests, backup/restore tests, storage/performance measurements and production security hardening. See `specs/014-testing-release.md`.

## Repository map
```
android/         Android app (app, core: common/design-system/database/security/network/voice/notifications, feature: 13 modules)
backend/         FastAPI service, migrations, tests, Dockerfile
rust/            Cargo workspace (4 crates)
data/            foods, recipes, health-references
specs/           001–014 specification documents (source of truth)
docs/            getting started, architecture, security
infrastructure/  deployment notes (Docker Compose uses root docker-compose.yml)
scripts/         food catalogue generators, Android module scaffold helper
```
