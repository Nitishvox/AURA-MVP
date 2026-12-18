"""Controlled tool gateway: allowlist, typed validation, permission checks,
idempotency keys, database transactions and audit records.

Agents can only call tools registered here. There is no arbitrary SQL, shell or
Python execution path for an agent. One gateway instance is bound to one user
and one database connection for the duration of a request.
"""
from __future__ import annotations

import hashlib
import json
import logging
import sqlite3
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Callable

from pydantic import BaseModel, ValidationError

from app.config import Settings
from app.database.connection import transaction

logger = logging.getLogger("aura.tools")


class ToolRejected(Exception):
    """The action was allowed by policy but is invalid or unsafe for this user's data."""


@dataclass
class ToolContext:
    conn: sqlite3.Connection
    settings: Settings
    user: dict
    now: datetime = field(default_factory=lambda: datetime.now(timezone.utc))


@dataclass(frozen=True)
class ToolSpec:
    name: str
    description: str
    agent: str
    input_model: type[BaseModel]
    handler: Callable[[ToolContext, Any], dict]
    default_allowed: bool = True

    def prompt_definition(self) -> dict:
        return {
            "name": self.name,
            "description": self.description,
            "parameters": self.input_model.model_json_schema(),
        }


def _clean_key(raw: str | None) -> str:
    key = (raw or "").strip() or str(uuid.uuid4())
    if len(key) > 128:
        key = "sha256:" + hashlib.sha256(key.encode("utf-8")).hexdigest()
    return key


class ToolGateway:
    def __init__(self, registry: dict[str, ToolSpec], settings: Settings, conn: sqlite3.Connection, user: dict):
        self.registry = registry
        self.settings = settings
        self.conn = conn
        self.user = user

    def _audit(self, conn: sqlite3.Connection, action: str, allowed: bool, detail: dict) -> None:
        conn.execute(
            "INSERT INTO audit_logs(id, user_id, actor, action, allowed, detail_json, created_at) VALUES (?, ?, 'tool_gateway', ?, ?, ?, ?)",
            (
                str(uuid.uuid4()), self.user["id"], action, int(allowed),
                json.dumps(detail, default=str), datetime.now(timezone.utc).isoformat(),
            ),
        )

    def _permission(self, conn: sqlite3.Connection, agent: str, tool: str, default: bool) -> bool:
        row = conn.execute(
            "SELECT allowed FROM agent_permissions WHERE user_id = ? AND agent_name = ? AND tool_name = ?",
            (self.user["id"], agent, tool),
        ).fetchone()
        return bool(row["allowed"]) if row is not None else default

    def _deny(self, tool_name: str, error: str, message: str, reason: str) -> dict:
        with transaction(self.conn) as conn:
            self._audit(conn, "tool.denied", False, {"tool": tool_name, "reason": reason, "error": error})
        return {"ok": False, "tool": tool_name, "error": error, "message": message}

    async def execute(
        self,
        tool_name: str,
        raw_args: dict,
        idempotency_key: str | None = None,
        agent_name: str | None = None,
    ) -> dict:
        spec = self.registry.get(tool_name)
        if spec is None:
            return self._deny(
                tool_name, "unknown_tool", "That action is not available. I did not do anything.", "not_registered"
            )
        try:
            args = spec.input_model.model_validate(raw_args if isinstance(raw_args, dict) else {})
        except ValidationError:
            return self._deny(
                tool_name, "invalid_arguments",
                "I could not validate that request, so nothing was saved. Please rephrase it with clear numbers and names.",
                "invalid_arguments",
            )

        key = _clean_key(idempotency_key)
        now = datetime.now(timezone.utc)
        try:
            with transaction(self.conn) as conn:
                # Permissions are always checked against the agent that owns the tool.
                if not self._permission(conn, spec.agent, spec.name, spec.default_allowed):
                    self._audit(conn, "tool.denied", False, {"tool": tool_name, "reason": "permission"})
                    return {
                        "ok": False, "tool": tool_name, "error": "permission_denied",
                        "message": "That action is turned off in your permissions. You can enable it in Settings.",
                    }
                existing = conn.execute(
                    "SELECT status, result_json FROM tool_executions WHERE user_id = ? AND idempotency_key = ?",
                    (self.user["id"], key),
                ).fetchone()
                if existing is not None:
                    result = json.loads(existing["result_json"])
                    result["replayed"] = True
                    return result

                ctx = ToolContext(conn=conn, settings=self.settings, user=self.user, now=now)
                try:
                    data = dict(spec.handler(ctx, args))
                    message = data.pop("message")
                    result = {
                        "ok": True, "tool": tool_name, "message": message, "data": data,
                        "idempotency_key": key, "replayed": False,
                    }
                    status = "ok"
                except ToolRejected as exc:
                    result = {
                        "ok": False, "tool": tool_name, "error": "rejected", "message": str(exc),
                        "idempotency_key": key, "replayed": False,
                    }
                    status = "rejected"
                conn.execute(
                    "INSERT INTO tool_executions(id, user_id, tool_name, idempotency_key, status, result_json, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    (
                        str(uuid.uuid4()), self.user["id"], tool_name, key, status,
                        json.dumps(result, default=str), now.isoformat(),
                    ),
                )
                self._audit(
                    conn, "tool.call", status == "ok",
                    {"tool": tool_name, "agent": spec.agent, "status": status, "idempotency_key": key},
                )
                return result
        except Exception:
            # Never log raw arguments here: they can contain personal health data.
            logger.exception("Tool execution failed: tool=%s", tool_name)
            return {
                "ok": False, "tool": tool_name, "error": "tool_failed",
                "message": "Something went wrong, so nothing was saved. Please try again.",
            }
