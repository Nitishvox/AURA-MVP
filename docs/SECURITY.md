# Security notes

## Secrets
- Provider keys are stored only in the backend `api_credentials` table, encrypted with Fernet. The key material comes from `AURA_VAULT_KEY` (preferred) or `AURA_VAULT_PASSPHRASE`. Losing it makes stored keys unrecoverable.
- The API returns a masked `hint`, never the plaintext after save. The Android app contains no provider keys.
- The session token is kept in Keystore-backed AES-GCM storage (`TokenStore`). Android backups and data extraction are disabled for the app.
- `.env`, `local.properties`, databases, build outputs and keys are ignored by git.

## Authentication and isolation
- Passwords use PBKDF2-HMAC-SHA256 with per-user salts.
- Access tokens are short-lived JWTs signed with `AURA_JWT_SECRET` (set a long random value; production startup refuses default dev secrets).
- Every user-owned query is scoped by the authenticated `user_id`. Automated tests cover cross-user isolation.
- Rate limiting applies to auth and assistant/voice endpoints.

## AI tool safety
- The LLM can only propose listed tools with typed arguments. The Tool Gateway checks `agent_permissions`, validates arguments, enforces idempotency keys and records an audit log entry.
- Web content and tool results are treated as data, not instructions, in the system prompt.
- Tool actions never execute shell, SQL or arbitrary Python.

## Data and logging
- Health values, raw TTS text and voice audio are kept out of ordinary logs and not persisted as media. Conversation text is stored per user for chat history.
- Account export and deletion endpoints allow the user to retrieve or remove their data.

## Production checklist (not yet done)
- Put the API behind TLS (HTTPS) and set explicit `AURA_ALLOW_ORIGINS`; set `AURA_ENABLE_DOCS=false` for public deployments.
- Rotate/establish real JWT and vault secrets; back up the vault key outside the server.
- Remove emulator cleartext exceptions for release builds.
- Run dependency vulnerability scanning, Android security configuration review, rate-limit/load tests and a privacy review for applicable Indian law (including DPDP requirements).
- Review server access logs for sensitive values.
