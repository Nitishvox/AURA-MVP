"""AURA backend application entry point."""
from __future__ import annotations

import json
import logging
import time
import uuid
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware

from app.api import account_routes, assistant_routes, auth_routes, credential_routes, food_routes, health_routes, profile_routes, sync_routes, voice_routes, wellness_routes
from app.config import Settings
from app.database.migrations import run_migrations
from app.database.seed import seed_reference_data
from app.orchestration.supervisor import Supervisor
from app.security.requests import RequestSecurityMiddleware

logger = logging.getLogger("aura.http")


def _configure_logging(level: str) -> None:
    logging.basicConfig(level=getattr(logging, level.upper(), logging.INFO), format="%(message)s")


def create_app(settings: Settings | None = None) -> FastAPI:
    resolved = settings or Settings.from_env()
    _configure_logging(resolved.log_level)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        resolved.validate_for_startup()
        if resolved.using_dev_secrets:
            logger.warning(json.dumps({"event": "dev_secrets_in_use", "message": "Set production secrets before deployment."}))
        run_migrations(resolved)
        seed_reference_data(resolved)
        app.state.settings = resolved
        app.state.supervisor = Supervisor(resolved)
        if resolved.serverless:
            logger.warning(json.dumps({
                "event": "ephemeral_storage",
                "message": "Serverless storage is temporary. Accounts and logs reset when the instance restarts.",
            }))
        logger.info(json.dumps({
            "event": "startup", "service": "aura-backend", "env": resolved.env,
            "request_protection": "signed+encrypted" if resolved.client_secret else "open",
        }))
        yield

    app = FastAPI(
        title="AURA API",
        description="Autonomous Personal Intelligence & Life Management — backend services.",
        version=health_routes.VERSION,
        lifespan=lifespan,
        docs_url="/docs" if resolved.enable_docs else None,
        redoc_url=None,
        openapi_url="/openapi.json" if resolved.enable_docs else None,
    )
    app.state.settings = resolved

    origins = list(resolved.allow_origins)
    app.add_middleware(
        CORSMiddleware,
        allow_origins=origins,
        allow_credentials=False,
        allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS"],
        allow_headers=[
            "Authorization", "Content-Type", "Idempotency-Key", "X-Aura-Timestamp", "X-Aura-Nonce",
            "X-Aura-Signature", "X-Aura-Encrypted", "X-Aura-Accept-Encrypted",
        ],
    )

    @app.middleware("http")
    async def request_logging(request: Request, call_next):
        request_id = str(uuid.uuid4())
        started = time.perf_counter()
        response = await call_next(request)
        duration_ms = round((time.perf_counter() - started) * 1000, 1)
        # Path and status only: no bodies, queries or health values are logged.
        logger.info(json.dumps({
            "event": "http_request", "request_id": request_id, "method": request.method,
            "path": request.url.path, "status": response.status_code, "duration_ms": duration_ms,
        }))
        response.headers["X-Request-Id"] = request_id
        response.headers["X-Content-Type-Options"] = "nosniff"
        response.headers["Cache-Control"] = "no-store"
        return response

    if resolved.client_secret:
        # Outermost middleware: rejects unsigned calls before any body parsing or route work.
        app.add_middleware(
            RequestSecurityMiddleware,
            secret=resolved.client_secret,
            skew_seconds=resolved.request_clock_skew_seconds,
        )

    app.include_router(health_routes.router)
    prefix = "/api/v1"
    app.include_router(auth_routes.router, prefix=prefix)
    app.include_router(profile_routes.router, prefix=prefix)
    app.include_router(credential_routes.router, prefix=prefix)
    app.include_router(food_routes.router, prefix=prefix)
    app.include_router(wellness_routes.router, prefix=prefix)
    app.include_router(voice_routes.router, prefix=prefix)
    app.include_router(assistant_routes.router, prefix=prefix)
    app.include_router(sync_routes.router, prefix=prefix)
    app.include_router(account_routes.router, prefix=prefix)
    return app


app = create_app()
