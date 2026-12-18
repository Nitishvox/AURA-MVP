# Infrastructure

This folder is reserved for deployment assets. The current MVP provides:

- `backend/Dockerfile` — production-style image for the FastAPI backend (Python 3.12 slim, non-root user, SQLite data volume at `/data`).
- `../docker-compose.yml` — builds the backend image, maps `127.0.0.1:8000`, reads `.env` and persists `/data` in a named volume.

## Usage
```bash
cp .env.example .env   # set strong AURA_JWT_SECRET and vault key/passphrase
docker compose up --build backend
```

## Still required for production
- TLS-terminating reverse proxy (HTTPS) and firewall rules. The Compose port binds to localhost only.
- Automated database/vault backups and restore drills.
- Metrics/log shipping (OpenTelemetry is planned, not wired in this MVP).
- Android release signing and App Bundle pipeline.
