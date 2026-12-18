# Getting started

> To deploy the backend on Vercel (FastAPI with signed and encrypted app requests), see [deploy/vercel/README.md](../deploy/vercel/README.md).

## Requirements
- Python 3.11+ (tested on 3.13)
- Rust toolchain (stable)
- JDK 17 and Android SDK with platform 34 and build-tools 34.0.0
- Optional: Docker for the backend image

## 1. Backend
```bash
cd backend
python -m pip install -r requirements.txt
cp ../.env.example ../.env   # edit secrets and optional provider keys
# The backend loads ../.env automatically at startup. Real shell variables take priority.
# Minimum if you prefer exporting manually:
export AURA_JWT_SECRET="a-long-random-secret-at-least-32-chars"
export AURA_VAULT_PASSPHRASE="a-different-long-passphrase"
uvicorn app.main:app --host 127.0.0.1 --port 8000
```
Open http://127.0.0.1:8000/health. Database migrations and seed data run at startup. Provider keys are optional: without them the assistant uses deterministic local specialists, TTS returns 503 and research uses cached/error results.

Run tests: `python -m pytest -q -p no:logging`.

## 2. Android
Create `android/local.properties` (not committed):
```properties
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```
Build:
```bash
cd android
export JAVA_HOME=/path/to/jdk-17
./gradlew :app:assembleDebug
```
APK: `android/app/build/outputs/apk/debug/app-debug.apk`.

The app's default server URL is `http://10.0.2.2:8000` (Android emulator loopback to the host). For a physical device use your computer's LAN IP or an HTTPS URL and change it in Settings → Server. Cleartext HTTP is permitted only for emulator loopback/localhost via `network_security_config.xml`.

## 3. Rust
```bash
cd rust
cargo test --workspace
```

## 4. Docker
```bash
docker compose up --build backend
```
Set `AURA_JWT_SECRET`, `AURA_VAULT_PASSPHRASE` (or `AURA_VAULT_KEY`) and any provider keys in `.env` or the environment first. Do not run with development defaults in production.
