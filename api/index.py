"""Vercel entrypoint for the AURA FastAPI backend.

Vercel detects the FastAPI `app` instance here, serves every route through it
and uses the repository root requirements.txt and .python-version.
Locally the backend still runs with: cd backend && uvicorn app.main:app
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend"
if str(BACKEND) not in sys.path:
    sys.path.insert(0, str(BACKEND))

from app.main import app  # noqa: E402,F401
