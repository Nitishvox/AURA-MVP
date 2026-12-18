"""Health check endpoint."""
from __future__ import annotations

import sqlite3
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, Response, status

from app.auth.dependencies import get_db

router = APIRouter(tags=["health"])
VERSION = "0.1.0"


@router.get("/health")
def health(response: Response, conn: sqlite3.Connection = Depends(get_db)):
    try:
        conn.execute("SELECT 1").fetchone()
        db_status = "ok"
    except sqlite3.Error:
        db_status = "error"
        response.status_code = status.HTTP_503_SERVICE_UNAVAILABLE
    return {
        "status": "ok" if db_status == "ok" else "degraded",
        "service": "aura-backend",
        "version": VERSION,
        "database": db_status,
        "time": datetime.now(timezone.utc).isoformat(),
    }


@router.get("/")
def root():
    return {"service": "AURA API", "version": VERSION, "docs": "/docs", "health": "/health"}
