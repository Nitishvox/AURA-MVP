"""Short-lived signed access tokens."""
from __future__ import annotations

from datetime import datetime, timedelta, timezone
from typing import Any

import jwt

from app.config import Settings

ALGORITHM = "HS256"


def create_access_token(user_id: str, settings: Settings) -> tuple[str, datetime]:
    now = datetime.now(timezone.utc)
    expires = now + timedelta(minutes=settings.access_token_minutes)
    payload = {"sub": user_id, "iat": int(now.timestamp()), "exp": int(expires.timestamp()), "typ": "access"}
    return jwt.encode(payload, settings.jwt_secret, algorithm=ALGORITHM), expires


def decode_access_token(token: str, settings: Settings) -> dict[str, Any]:
    payload = jwt.decode(token, settings.jwt_secret, algorithms=[ALGORITHM])
    if payload.get("typ") != "access" or not payload.get("sub"):
        raise jwt.InvalidTokenError("Invalid token type")
    return payload
