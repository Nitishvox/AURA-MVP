"""Small in-memory sliding-window rate limiter for sensitive endpoints."""
from __future__ import annotations

import time
from collections import defaultdict, deque

from fastapi import HTTPException, status


class SlidingWindowLimiter:
    def __init__(self, limit: int, window_seconds: int):
        self.limit = limit
        self.window_seconds = window_seconds
        self._hits: dict[str, deque[float]] = defaultdict(deque)

    def check(self, key: str) -> None:
        now = time.monotonic()
        hits = self._hits[key]
        while hits and now - hits[0] > self.window_seconds:
            hits.popleft()
        if len(hits) >= self.limit:
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail="Too many requests. Wait a moment and try again.",
            )
        hits.append(now)


_limiter = SlidingWindowLimiter(limit=30, window_seconds=60)
_auth_limiter = SlidingWindowLimiter(limit=30, window_seconds=60)


def check_assistant_rate(user_id: str) -> None:
    _limiter.check(f"assistant:{user_id}")


def check_auth_rate(ip: str) -> None:
    _auth_limiter.check(f"auth:{ip}")
