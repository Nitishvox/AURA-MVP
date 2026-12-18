# 004 — Auth and security

## Implemented
- Email/password accounts. Passwords hashed with PBKDF2-HMAC-SHA256 and per-user salt. Short-lived JWT access tokens (default 60 minutes).
- Every user-owned row carries `user_id`; APIs derive the user from the token and never trust a client-supplied user id.
- Credential vault: 25 slots (1–15 primary, 16–20 emergency, 21–25 reserved). Keys are encrypted with Fernet derived from `AURA_VAULT_KEY` or `AURA_VAULT_PASSPHRASE`. One active credential per provider. Reserved slots cannot be active. No auto-rotation. API responses include only a masked hint, never plaintext.
- Inworld TTS resolves the active Inworld vault slot first, then the server env key. Health status is recorded on use.
- Android stores the session token, email and name encrypted with an Android Keystore AES-GCM key. Backups are disabled (`allowBackup=false`, data extraction rules exclude secrets and databases).
- Tool gateway: typed Pydantic schemas, `agent_permissions` checks, idempotency keys, transactions and `audit_logs`.
- Health values are excluded from structured request logs. Raw spoken TTS text and voice recordings are not persisted. State-changing reminders require user action; phone calls and OS settings are never changed silently.
- Account export (JSON) and account deletion endpoints exist.
- Auth and assistant rate limiting; request validation via Pydantic; file/upload endpoints are not present in this MVP.
- CORS is configurable with `AURA_ALLOW_ORIGINS`; development defaults to `*`, production should set explicit origins.
- App-to-server request protection (AURA1, enabled when `AURA_CLIENT_SECRET` is set; required on Vercel production):
  - Every `/api/v1/*` request needs `X-Aura-Timestamp`, `X-Aura-Nonce` and `X-Aura-Signature`. The signature is HMAC-SHA256 over method, path+query, timestamp, nonce and SHA-256 of the raw body. Missing, wrong, stale (over 300 s) or replayed nonces return 401.
  - JSON request bodies and replies use AES-256-GCM (12-byte IV, 128-bit tag). The associated data binds the ciphertext to method, path+query, timestamp and nonce.
  - AES and HMAC keys are derived from the single shared `AURA_CLIENT_SECRET` with HMAC-SHA256 domain separation (`AURA-v1-enc`, `AURA-v1-mac`).
  - The Android app stores the access key encrypted with Android Keystore, never displays it again, signs and encrypts when it is present, and decrypts replies.
  - `/health` stays unsigned for connectivity checks. `/docs` and `/openapi.json` are disabled in the Vercel setup.
  - Limit: a shared key embedded in an APK can be extracted by a skilled attacker. Per-user JWT auth and HTTPS remain the primary account protection; rotate the access key if it leaks.
- Router-level `/health` reports database status only; no secrets, tokens or bodies are logged.

## Gaps before production
- TLS termination must be provided by the deployment proxy; Android cleartext is allowed only for `10.0.2.2`/`localhost` emulator development.
- No refresh tokens, device management, password reset or email verification.
- No dependency-vulnerability scan, penetration test or formal DPDP Act review has been done.
- Emergency-slot activation via `AURA_ALLOW_EMERGENCY_KEYS` is a server setting, not exposed in the Android UI.
- Server logs still use uvicorn access logs; review log redaction before production.
