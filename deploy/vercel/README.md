# Vercel deployment for the AURA backend

The FastAPI backend runs on Vercel as one Python Function. Vercel detects FastAPI from the root
`requirements.txt` and the `app` object in `api/index.py`. No build command or output directory is needed.

## Files Vercel reads (repository root)

| File | Purpose |
|---|---|
| `api/index.py` | FastAPI entrypoint. Adds `backend/` to the import path and exports `app`. |
| `requirements.txt` | Runtime Python packages. |
| `.python-version` | Pins Python 3.12 (same as the Dockerfile). |
| `vercel.json` | Function options: 60 s duration and the backend/data files to bundle. |

The rest of the backend stays in `backend/`. The Android app stays in `android/`.

## First deploy

1. Generate local secrets (already done if `deploy/vercel/SECRETS.local.md` exists):

   ```bash
   python scripts/generate_vercel_secrets.py
   ```

   The file `deploy/vercel/SECRETS.local.md` contains real values and is ignored by git.
   Never commit it or send it anywhere.

2. Push the code to GitHub. In Vercel: **Add New > Project > Import** your `AURA-MVP` repository.
   - **Root Directory:** repository root (leave empty / `./`)
   - **Framework Preset:** FastAPI (detected automatically)
   - **Build Command / Output Directory / Install Command:** leave defaults
3. Open **Project > Settings > Environment Variables** and add each variable from the
   "Vercel environment variables" table in `SECRETS.local.md` for Production (and Preview if used).
   At minimum:
   - `AURA_ENV=production`
   - `AURA_JWT_SECRET` (long random value)
   - `AURA_VAULT_PASSPHRASE` (long random value)
   - `AURA_CLIENT_SECRET` (long random value, at least 24 characters - the app access key)
   - `AURA_ENABLE_DOCS=false`
   - `AURA_DATABASE_PATH=/tmp/aura.db`
4. Deploy (or redeploy after adding variables).
5. Test:

   ```bash
   curl https://<your-project>.vercel.app/health
   ```

   Expected: `{"status":"ok","service":"aura-backend","version":"0.1.0","database":"ok",...}`.

## Connect the Android app

1. Open the app: **Settings > Server and sync**.
2. Enter `https://<your-project>.vercel.app` in **AURA server URL** and tap **Save URL**.
   A bare host such as `your-project.vercel.app` also works; `https://` is added.
3. Paste the `AURA_CLIENT_SECRET` value from `SECRETS.local.md` into **Server access key**
   and tap **Save key**. It is stored encrypted with Android Keystore.
4. Tap **Test connection**. The app shows "Server is reachable." when `/health` answers.
5. Create an account or sign in. The app now sends signed and encrypted API requests.

For an Android emulator with a local backend, use `http://10.0.2.2:8000` and leave the access
key empty (local development has no client secret unless you set one in `.env`).

## Request protection (AURA1)

- **TLS:** Vercel serves HTTPS. The Android network security config blocks cleartext except
  `10.0.2.2`/`localhost`.
- **Signing:** each request has `X-Aura-Timestamp`, `X-Aura-Nonce` and `X-Aura-Signature`.
  The signature is HMAC-SHA256 over method, path, timestamp, nonce and body hash.
  Nonces are one-time values, so a captured request cannot be replayed. Requests more than
  300 seconds away from server time are rejected (`AURA_REQUEST_CLOCK_SKEW_SECONDS`).
- **Encryption:** JSON request bodies and replies use AES-256-GCM (12-byte IV, 128-bit tag,
  authenticated associated data bound to method, path, timestamp and nonce).
- **Key derivation:** both the AES key and the HMAC key are derived from `AURA_CLIENT_SECRET`
  with HMAC-SHA256 domain separation (`AURA-v1-enc`, `AURA-v1-mac`).
- **Passwords and vault:** passwords use PBKDF2-HMAC-SHA256 (390,000 iterations, per-password
  salt). Provider API keys are encrypted on the server and only a masked hint is returned.
- If `AURA_CLIENT_SECRET` is not set, the API accepts unsigned calls (development only).
  On Vercel with `AURA_ENV=production`, the server refuses to start without it.

Honest limit: a shared key inside an app can be extracted from any APK by a skilled attacker.
The access key blocks random callers and adds integrity; per-user JWT tokens still protect each
account. Rotate `AURA_CLIENT_SECRET` if the APK or key is shared publicly.

## Important limit: storage on Vercel is temporary

Vercel Functions can write only to `/tmp`, which is per-instance and temporary. In this version:

- `AURA_DATABASE_PATH=/tmp/aura.db`; accounts, synced logs, chat history, daily snapshots and
  vault keys reset when the instance restarts or a new instance starts.
- The catalogue (100 dishes) is seeded automatically from `data/foods/south_indian_foods.json`
  on startup.
- Local logging in the app still works offline and survives on the phone.
- Durable server storage is the next step: connect a managed database (for example Turso or
  Postgres/Neon) instead of SQLite. Do not rely on Vercel for permanent saving until then.
- If you later use provider keys, set `GROQ_API_KEY`, `INWORLD_API_KEY` or `TAVILY_API_KEY`
  in Vercel environment variables for now, because vault entries are not durable on `/tmp`.

## Local check before deploying

```bash
cd backend
python -m pytest -q -p no:logging
cd ..
python -c "import sys; sys.path.insert(0, 'api'); import index; print(index.app.title)"
```

Or run the production shape locally with serverless mode:

```bash
VERCEL=1 AURA_ENV=development AURA_DATABASE_PATH=/tmp/aura_local.db \
AURA_CLIENT_SECRET="<your key>" python -m uvicorn api.index:app --host 127.0.0.1 --port 8000
```
