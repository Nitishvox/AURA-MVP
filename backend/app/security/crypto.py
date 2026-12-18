"""Fernet encryption for stored provider credentials. Plaintext keys never leave the server."""
from __future__ import annotations

import base64
import hashlib

from cryptography.fernet import Fernet, InvalidToken

from app.config import Settings


def derive_fernet_key(settings: Settings) -> bytes:
    if settings.vault_key:
        raw = settings.vault_key.encode("utf-8")
        try:
            decoded = base64.urlsafe_b64decode(raw)
            if len(decoded) == 32:
                return raw
        except Exception:
            pass
        return base64.urlsafe_b64encode(hashlib.sha256(raw).digest())
    material = f"{settings.jwt_secret}:{settings.vault_passphrase}".encode("utf-8")
    return base64.urlsafe_b64encode(hashlib.sha256(material).digest())


class SecretVault:
    def __init__(self, settings: Settings):
        self._fernet = Fernet(derive_fernet_key(settings))

    def encrypt(self, plaintext: str) -> str:
        return self._fernet.encrypt(plaintext.encode("utf-8")).decode("ascii")

    def decrypt(self, token: str) -> str:
        try:
            return self._fernet.decrypt(token.encode("ascii")).decode("utf-8")
        except InvalidToken as exc:
            raise ValueError("Stored credential could not be decrypted.") from exc


def key_hint(api_key: str) -> str:
    """A short non-secret hint. The plaintext key is never returned by the API."""
    tail = api_key[-4:] if len(api_key) >= 8 else ""
    return f"••••{tail}" if tail else "••••"
