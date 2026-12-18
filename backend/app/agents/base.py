"""Common agent contract and shared data types."""
from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime
from typing import Any

from app.config import Settings
from app.tools.gateway import ToolGateway


@dataclass
class ProposedAction:
    tool: str
    args: dict[str, Any]
    confidence: float = 0.85


@dataclass
class AgentPlan:
    intent: str
    actions: list[ProposedAction] = field(default_factory=list)
    reply_hint: str | None = None
    reply_direct: str | None = None


@dataclass
class AgentContext:
    user: dict
    settings: Settings
    now: datetime
    local_now: datetime
    tz_offset_minutes: int
    glass_ml: float = 250.0


class BaseAgent:
    """Every specialist implements: understand -> plan -> propose_actions -> execute -> evaluate."""

    name: str = "base"
    tool_names: tuple[str, ...] = ()

    async def understand(self, request: str, context: AgentContext) -> AgentPlan | None:
        return None

    async def plan(self, intent: AgentPlan, context: AgentContext) -> AgentPlan:
        return intent

    async def propose_actions(self, plan: AgentPlan) -> list[ProposedAction]:
        if self.tool_names:
            return [action for action in plan.actions if action.tool in self.tool_names]
        return list(plan.actions)

    async def execute(self, actions: list[ProposedAction], gateway: ToolGateway, idempotency_base: str) -> list[dict]:
        results: list[dict] = []
        for index, action in enumerate(actions):
            results.append(
                await gateway.execute(
                    action.tool, action.args, idempotency_key=f"{idempotency_base}:{index}:{action.tool}"
                )
            )
        return results

    async def evaluate(self, results: list[dict]) -> bool:
        return all(bool(result.get("ok")) for result in results)
