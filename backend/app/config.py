"""Application settings loaded from environment variables."""
from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_JWT_SECRET = "dev-only-change-me-jwt-secret"
DEFAULT_VAULT_PASSPHRASE = "dev-only-change-me-vault-passphrase"


def _bool(value: str | None, default: bool = False) -> bool:
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


def load_env_file(path: Path) -> None:
    """Load KEY=VALUE pairs from a .env file without overriding real environment variables."""
    if not path.is_file():
        return
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except OSError:
        return
    for raw_line in lines:
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        if line.lower().startswith("export "):
            line = line[7:].strip()
        key, _, value = line.partition("=")
        key = key.strip()
        if not key or key in os.environ:
            continue
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in {"'", '"'}:
            value = value[1:-1]
        os.environ[key] = value


def load_env_files() -> None:
    """Read .env from the repo root, then backend/.env. Existing env values win."""
    for candidate in (REPO_ROOT / ".env", REPO_ROOT / "backend" / ".env"):
        load_env_file(candidate)


def _resolve_path(value: str) -> str:
    """Resolve relative data paths from the repo root so the backend works from any folder."""
    if value == ":memory:":
        return value
    path = Path(value).expanduser()
    if not path.is_absolute():
        path = REPO_ROOT / path
    return str(path.resolve())


@dataclass(frozen=True)
class Settings:
    env: str = "development"
    database_path: str = str(REPO_ROOT / "backend" / "aura.db")
    data_dir: str = str(REPO_ROOT / "data")
    jwt_secret: str = DEFAULT_JWT_SECRET
    access_token_minutes: int = 60
    vault_key: str | None = None
    vault_passphrase: str = DEFAULT_VAULT_PASSPHRASE
    groq_api_key: str | None = None
    groq_model: str = "openai/gpt-oss-120b"
    groq_base_url: str = "https://api.groq.com/openai/v1"
    inworld_api_key: str | None = None
    inworld_voice: str = "Sarah"
    inworld_model: str = "inworld-tts-2-flash"
    tavily_api_key: str | None = None
    allow_origins: tuple[str, ...] = ("*",)
    log_level: str = "INFO"
    enable_docs: bool = True
    allow_emergency_keys: bool = False
    client_secret: str | None = None
    request_clock_skew_seconds: int = 300
    serverless: bool = False

    @classmethod
    def from_env(cls) -> "Settings":
        load_env_files()
        origins = os.getenv("AURA_ALLOW_ORIGINS", "*")
        serverless = _bool(os.getenv("VERCEL")) or bool(os.getenv("VERCEL_ENV")) or _bool(os.getenv("AURA_SERVERLESS"))
        # Vercel Functions can write only to /tmp, which is temporary storage.
        default_db = "/tmp/aura.db" if serverless else "backend/aura.db"
        return cls(
            env=os.getenv("AURA_ENV", "development"),
            database_path=_resolve_path(os.getenv("AURA_DATABASE_PATH", default_db)),
            data_dir=_resolve_path(os.getenv("AURA_DATA_DIR", "data")),
            jwt_secret=os.getenv("AURA_JWT_SECRET", DEFAULT_JWT_SECRET),
            access_token_minutes=int(os.getenv("AURA_ACCESS_TOKEN_MINUTES", "60")),
            vault_key=os.getenv("AURA_VAULT_KEY"),
            vault_passphrase=os.getenv("AURA_VAULT_PASSPHRASE", DEFAULT_VAULT_PASSPHRASE),
            groq_api_key=os.getenv("GROQ_API_KEY"),
            groq_model=os.getenv("AURA_GROQ_MODEL", "openai/gpt-oss-120b"),
            groq_base_url=os.getenv("AURA_GROQ_BASE_URL", "https://api.groq.com/openai/v1"),
            inworld_api_key=os.getenv("INWORLD_API_KEY"),
            inworld_voice=os.getenv("AURA_INWORLD_VOICE", "Sarah"),
            inworld_model=os.getenv("AURA_INWORLD_MODEL", "inworld-tts-2-flash"),
            tavily_api_key=os.getenv("TAVILY_API_KEY"),
            allow_origins=tuple(o.strip() for o in origins.split(",") if o.strip()),
            log_level=os.getenv("AURA_LOG_LEVEL", "INFO"),
            enable_docs=_bool(os.getenv("AURA_ENABLE_DOCS"), True),
            allow_emergency_keys=_bool(os.getenv("AURA_ALLOW_EMERGENCY_KEYS"), False),
            client_secret=(os.getenv("AURA_CLIENT_SECRET") or "").strip() or None,
            request_clock_skew_seconds=int(os.getenv("AURA_REQUEST_CLOCK_SKEW_SECONDS", "300")),
            serverless=serverless,
        )

    @property
    def using_dev_secrets(self) -> bool:
        return self.jwt_secret == DEFAULT_JWT_SECRET or (
            self.vault_key is None and self.vault_passphrase == DEFAULT_VAULT_PASSPHRASE
        )

    def validate_for_startup(self) -> None:
        if self.env == "production" and self.using_dev_secrets:
            raise RuntimeError(
                "AURA_JWT_SECRET and AURA_VAULT_KEY (or AURA_VAULT_PASSPHRASE) must be set in production."
            )
        if self.env == "production" and self.serverless and not self.client_secret:
            raise RuntimeError(
                "AURA_CLIENT_SECRET must be set on the serverless deployment so only the app can call the API."
            )
        if self.client_secret is not None and len(self.client_secret) < 24:
            raise RuntimeError("AURA_CLIENT_SECRET must be at least 24 characters.")

    @property
    def data_path(self) -> Path:
        return Path(self.data_dir)
