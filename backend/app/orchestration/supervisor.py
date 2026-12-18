"""Supervisor orchestration: route to the LLM or built-in specialists, execute only
validated tools through the gateway and persist the conversation."""
from __future__ import annotations

import json
import logging
import re
import sqlite3
import uuid
from datetime import datetime, timezone

from app.agents.base import AgentContext, AgentPlan, ProposedAction
from app.agents.parsing import normalize_text
from app.agents.rules import (
    AnalyticsAgent, ExerciseAgent, FoodAgent, HydrationAgent, LearningAgent, MemoryAgent,
    ResearchAgent, ScheduleAgent, SleepAgent,
)
from app.config import Settings
from app.llm.groq_client import GroqClient, GroqError
from app.llm.key_vault import CredentialBusy, CredentialError, record_runtime_health, resolve_credential
from app.orchestration.prompt import build_system_prompt
from app.tools.gateway import ToolGateway
from app.tools.handlers import build_registry, resolve_timezone

logger = logging.getLogger("aura.supervisor")

FALLBACK_REPLY = (
    "I can log water, meals, study sessions, exercise and sleep; add or complete tasks; "
    "suggest a day plan; show a daily summary; and search the web. "
    "Try: \"I studied Python for 2 hours and completed inheritance\" or \"I drank 500 ml water\"."
)


class Supervisor:
    def __init__(self, settings: Settings, groq_client: GroqClient | None = None):
        self.settings = settings
        self.registry = build_registry()
        self.groq = groq_client or GroqClient()
        agents = [
            HydrationAgent(), LearningAgent(), ExerciseAgent(), SleepAgent(), FoodAgent(),
            ScheduleAgent(), ResearchAgent(), MemoryAgent(), AnalyticsAgent(),
        ]
        self.agents = {agent.name: agent for agent in agents}
        self.local_order = [
            self.agents["hydration_agent"], self.agents["learning_agent"], self.agents["exercise_agent"],
            self.agents["sleep_agent"], self.agents["food_agent"], self.agents["schedule_agent"],
            self.agents["research_agent"], self.agents["memory_agent"],
        ]

    def _context(self, conn: sqlite3.Connection, user: dict) -> AgentContext:
        now = datetime.now(timezone.utc)
        tz = resolve_timezone(user.get("timezone", "Asia/Kolkata"))
        local_now = now.astimezone(tz)
        offset = int(local_now.utcoffset().total_seconds() // 60)
        prefs = conn.execute(
            "SELECT glass_ml FROM hydration_preferences WHERE user_id = ?", (user["id"],)
        ).fetchone()
        return AgentContext(
            user=user, settings=self.settings, now=now, local_now=local_now,
            tz_offset_minutes=offset, glass_ml=float(prefs["glass_ml"]) if prefs else 250.0,
        )

    @staticmethod
    def _session(conn: sqlite3.Connection, user_id: str, session_id: str | None, message: str, now_iso: str) -> str:
        if session_id:
            row = conn.execute(
                "SELECT id FROM conversation_sessions WHERE id = ? AND user_id = ?", (session_id, user_id)
            ).fetchone()
            if row is not None:
                return row["id"]
        new_id = str(uuid.uuid4())
        conn.execute(
            "INSERT INTO conversation_sessions(id, user_id, title, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
            (new_id, user_id, message.strip()[:60] or "New conversation", now_iso, now_iso),
        )
        return new_id

    @staticmethod
    def _greeting(name: str) -> str:
        first = (name or "there").split()[0]
        return (
            f"Hi {first}! I can log water, meals, study, exercise and sleep, add tasks, suggest a day plan, "
            "or research a topic. What would you like to do?"
        )

    @staticmethod
    def _compact_actions(results: list[dict]) -> list[dict]:
        compact = []
        for result in results:
            item = {"tool": result.get("tool"), "ok": bool(result.get("ok")), "message": result.get("message")}
            if result.get("error"):
                item["error"] = result["error"]
            compact.append(item)
        return compact

    async def _execute_llm_actions(
        self, conn: sqlite3.Connection, user: dict, actions: list[dict], gateway: ToolGateway, seed: str
    ) -> list[dict]:
        results: list[dict] = []
        for index, action in enumerate(actions[:3]):
            tool = str(action.get("tool", ""))
            raw_args = action.get("args") if isinstance(action.get("args"), dict) else {}
            spec = self.registry.get(tool)
            if spec is None:
                results.append(await gateway.execute(tool, raw_args, idempotency_key=f"{seed}:llm{index}"))
                continue
            agent = self.agents.get(spec.agent)
            if agent is None:
                results.append(await gateway.execute(tool, raw_args, idempotency_key=f"{seed}:llm{index}"))
                continue
            plan = AgentPlan(intent="llm_proposed_action", actions=[ProposedAction(tool, raw_args, 0.7)])
            proposed = await agent.propose_actions(plan)
            action_results = await agent.execute(proposed[:1], gateway, f"{seed}:llm{index}")
            await agent.evaluate(action_results)
            results.extend(action_results)
        return results

    async def handle_message(
        self,
        conn: sqlite3.Connection,
        user: dict,
        message: str,
        session_id: str | None = None,
        idempotency_key: str | None = None,
    ) -> dict:
        message = " ".join(message.split())
        if not message:
            raise ValueError("Message is empty.")
        now = datetime.now(timezone.utc)
        now_iso = now.isoformat()
        message_id = str(uuid.uuid4())
        session = self._session(conn, user["id"], session_id, message, now_iso)
        conn.execute(
            "INSERT INTO conversation_messages(id, session_id, user_id, role, content, created_at) VALUES (?, ?, ?, 'user', ?, ?)",
            (message_id, session, user["id"], message[:4000], now_iso),
        )
        conn.commit()

        history_rows = conn.execute(
            "SELECT role, content FROM conversation_messages WHERE user_id = ? AND session_id = ? AND id != ? "
            "ORDER BY created_at DESC, rowid DESC LIMIT 6",
            (user["id"], session, message_id),
        ).fetchall()
        history = [{"role": r["role"], "content": r["content"]} for r in reversed(history_rows)]

        seed = idempotency_key or message_id
        context = self._context(conn, user)
        gateway = ToolGateway(self.registry, self.settings, conn, user)
        mode = "local"
        notice: str | None = None
        model: str | None = None
        llm_payload: dict | None = None
        credential = None

        try:
            credential = resolve_credential(conn, self.settings, user["id"], "groq")
        except CredentialBusy as exc:
            notice = exc.message
        except CredentialError as exc:
            notice = exc.message
        except Exception:
            logger.exception("Credential resolution failed")
            notice = "The AI credential could not be loaded. The built-in assistant handled this request."

        if credential is not None:
            system_prompt = build_system_prompt(conn, user, self.registry, context.now)
            try:
                llm_payload = self.groq.complete_json(credential, system_prompt, history, message)
                mode = "llm"
                model = credential.model
                record_runtime_health(conn, credential.credential_id, "healthy")
                conn.commit()
            except GroqError as exc:
                record_runtime_health(conn, credential.credential_id, exc.kind, exc.message)
                conn.commit()
                if exc.kind == "rate_limited":
                    notice = "The AI service is rate limited, so the built-in assistant handled this request."
                elif exc.kind == "invalid":
                    notice = "The active Groq key was rejected. The built-in assistant handled this request."
                else:
                    notice = "The AI service is unavailable, so the built-in assistant handled this request."
            except Exception:
                logger.exception("Unexpected LLM failure")
                notice = "The AI service failed, so the built-in assistant handled this request."

        results: list[dict] = []
        agent_names: list[str] = []
        if llm_payload is not None:
            agent_names = ["supervisor"]
            results = await self._execute_llm_actions(conn, user, llm_payload["actions"], gateway, seed)
            action_messages = [r["message"] for r in results if r.get("message")]
            reply = llm_payload["reply"].strip()
            extras = [m for m in action_messages if m not in reply]
            if extras:
                reply = reply + "\n\n" + "\n".join(extras)
        else:
            # Local orchestration: understand -> plan for every matching specialist -> dedupe
            # tool actions -> execute through the guarded gateway -> combine replies.
            normalized = normalize_text(message)
            candidates: list[tuple] = []
            seen_plans: set[tuple] = set()

            def add_candidate(agent, candidate_plan: AgentPlan | None) -> None:
                if candidate_plan is None:
                    return
                key = (
                    candidate_plan.intent,
                    tuple(
                        (action.tool, json.dumps(action.args, sort_keys=True, default=str))
                        for action in candidate_plan.actions
                    ),
                )
                if key in seen_plans:
                    return
                seen_plans.add(key)
                candidates.append((agent, candidate_plan))

            for agent in self.local_order:
                if len(candidates) >= 3:
                    break
                candidate = await agent.understand(message, context)
                if candidate is not None:
                    add_candidate(agent, await agent.plan(candidate, context))
            if re.search(r"\b(?:summary|overview|daily report|how am i doing)\b", normalized):
                analytics = self.agents["analytics_agent"]
                add_candidate(analytics, await analytics.plan(
                    AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})]), context
                ))
            candidates = candidates[:3]
            agent_names = [agent.name for agent, _ in candidates]
            if not candidates:
                compact = normalized.strip(" ?!.")
                if compact in {"hi", "hello", "hey", "namaste", "hi aura", "hello aura", "good morning", "good afternoon", "good evening"}:
                    reply = self._greeting(user.get("name", "there"))
                else:
                    reply = FALLBACK_REPLY
            else:
                pieces: list[str] = []
                executed: set[str] = set()
                for agent_index, (agent, plan) in enumerate(candidates):
                    actions = await agent.propose_actions(plan)
                    unique_actions: list[ProposedAction] = []
                    for action in actions:
                        marker = f"{action.tool}:{json.dumps(action.args, sort_keys=True, default=str)}"
                        if marker in executed:
                            continue
                        executed.add(marker)
                        unique_actions.append(action)
                    if not unique_actions:
                        if plan.reply_direct:
                            pieces.append(plan.reply_direct)
                        continue
                    agent_results = await agent.execute(unique_actions, gateway, f"{seed}:local{agent_index}")
                    await agent.evaluate(agent_results)
                    results.extend(agent_results)
                    if plan.reply_direct:
                        pieces.append(plan.reply_direct)
                    else:
                        pieces.extend(str(r.get("message", "")) for r in agent_results if r.get("message"))
                        if plan.reply_hint and agent_results and all(r.get("ok") for r in agent_results):
                            pieces.append(plan.reply_hint)
                deduped: list[str] = []
                seen_pieces: set[str] = set()
                for piece in pieces:
                    clean_piece = piece.strip()
                    if clean_piece and clean_piece not in seen_pieces:
                        seen_pieces.add(clean_piece)
                        deduped.append(clean_piece)
                reply = " ".join(deduped) or FALLBACK_REPLY

        reply = reply[:4000]
        compact = self._compact_actions(results)
        try:
            conn.execute(
                "INSERT INTO conversation_messages(id, session_id, user_id, role, content, actions_json, created_at) VALUES (?, ?, ?, 'assistant', ?, ?, ?)",
                (str(uuid.uuid4()), session, user["id"], reply, json.dumps(compact), datetime.now(timezone.utc).isoformat()),
            )
            conn.execute(
                "UPDATE conversation_sessions SET updated_at = ? WHERE id = ? AND user_id = ?",
                (datetime.now(timezone.utc).isoformat(), session, user["id"]),
            )
            conn.commit()
        except Exception:
            conn.rollback()
            logger.exception("Could not persist assistant message")

        return {
            "reply": reply,
            "session_id": session,
            "mode": mode,
            "model": model,
            "ai_configured": credential is not None,
            "notice": notice,
            "actions": results,
            "orchestration": {
                "mode": mode,
                "agents": agent_names,
                "tools": [str(r.get("tool")) for r in results if r.get("tool")],
            },
        }
