# 014 — Testing and release

## Checks run in this build
- Backend: `cd backend && python -m pytest -q -p no:logging` — **25 passed** (3 third-party deprecation/key-length warnings). Tests cover health, auth, validation, credential vault and masking, tool gateway permissions/idempotency, assistant local mode, food, hydration restriction, wellness references, research cache, sync push, account export/delete, TTS request shape and Inworld vault-key resolution.
- Rust: `cd rust && cargo test --workspace` — all workspace unit/doc tests pass (exit code 0).
- Android: `cd android && ./gradlew :app:assembleDebug` (JDK 17) — **BUILD SUCCESSFUL**, debug APK at `android/app/build/outputs/apk/debug/app-debug.apk` (about 9.4 MB).

## Android emulator smoke run (API 34, x86_64, 1080x2400, headless)
Run against a local backend with no provider keys. Observed:
- Onboarding rendered; "Let's Start" led to Home; the Android 13+ notification permission prompt appeared.
- Offline/manual water logging: +250 ml updated Hydration to 12.5% and showed a notice.
- Offline local assistant: typed message logged +500 ml water (Hydration 37.5%, overall score updated); the reply "Logged 500 ml of water." displayed in chat.
- Settings → Create account registered `ravi@example.com` (backend log: `POST /auth/register 201`), pushed hydration preferences (`PUT /wellness/preferences 200`), loaded the credential vault (`GET /credentials 200`) and synced pending local records (`POST /sync/push 200`, "Synced 2 item(s)."). Server DB contained the two water logs and preferences.
- Signed-in assistant: suggestion "I studied Python for 2 hours and completed inheritance" returned "Logged 120 minutes of Python — topic: inheritance."; backend log showed `POST /assistant/message 200`; server DB had the study session and an audit `tool.call`; the app mirrored it into Room (Progress showed Learning 100.0 and Study 120 min). The client then requested `/voice/tts`, received 503 (no Inworld key), and kept the text reply without crashing.
- Food overlay rendered 63 dishes with regional names and estimate labels; adding Appam logged "1 × Appam · 100 kcal · estimate" and the background sync pushed it to the server `food_logs` table.
- Screens viewed: Onboarding, Home, Assistant, Progress, Wellness, Settings, Food. No fatal exceptions appeared in logcat during these steps.

## Not run / not verified
- No live Groq, Inworld or Tavily calls were made; no provider keys were supplied. Groq LLM mode and Inworld audio playback remain untested.
- No physical-device run. Screens compiled but not opened in the smoke run: Hydration, Exercise, Sleep, Learning, Schedule, Research. Voice input (microphone), voice interruption, audible device TTS, notification delivery/actions, credential vault add/test/delete via UI, account sign-out/login, light theme, research search and account export/delete were not exercised in the app.
- Room migration from an older schema was not tested (fresh install only).
- No JUnit, Compose UI, instrumentation, load, battery or security tests exist yet.
- Health Connect, photo food logging, hydration reminders and the Rust JNI/UniFFI bridge are not implemented.
- Backup/restore, real database migration tests and storage budget measurements are pending.

## Release criteria (not yet met)
Do not treat AURA as production-ready until core features run on device, secrets are verified absent from APK/logs, user isolation and TLS are verified in deployment, migrations/backup pass, voice interruption and offline logging are device-tested, quiet hours and Health Connect permissions work, AI tool validation and duplicate prevention are exercised live, storage stays within 200 MB, performance is measured on reference hardware, and security/privacy reviews (including applicable Indian DPDP requirements) are complete.
