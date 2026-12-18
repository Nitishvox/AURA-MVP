"""Application settings loaded from environment variables."""
from __future__ import annotations

import os
from dataclasses import dataclass, field
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_JWT_SECRET = "dev-only-change-me-jwt-secret"
DEFAULT_VAULT_PASSPHRASE = "dev-only-change-me-vault-passphrase"


def _bool(value: str | None, default: bool = False) -> bool:
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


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

    @classmethod
    def from_env(cls) -> "Settings":
        origins = os.getenv("AURA_ALLOW_ORIGINS", "*")
        return cls(
            env=os.getenv("AURA_ENV", "development"),
            database_path=os.getenv("AURA_DATABASE_PATH", str(REPO_ROOT / "backend" / "aura.db")),
            data_dir=os.getenv("AURA_DATA_DIR", str(REPO_ROOT / "data")),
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

    @property
    def data_path(self) -> Path:
        return Path(self.data_dir)
