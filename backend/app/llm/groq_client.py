"""Groq chat-completions client for GPT-OSS-120B with bounded retries and error classes."""
from __future__ import annotations

import json
import time
from typing import Any

import httpx

from app.llm.key_vault import ResolvedCredential


class GroqError(Exception):
    def __init__(self, kind: str, message: str = "AI provider request failed."):
        super().__init__(message)
        self.kind = kind  # invalid | rate_limited | error | bad_output
        self.message = message


def _extract_json(text: str) -> dict[str, Any]:
    cleaned = text.strip()
    if cleaned.startswith("```"):
        cleaned = cleaned.strip("`")
        if cleaned.lower().startswith("json"):
            cleaned = cleaned[4:].strip()
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start == -1 or end == -1 or end <= start:
        raise GroqError("bad_output", "Model did not return JSON.")
    try:
        parsed = json.loads(cleaned[start : end + 1])
    except json.JSONDecodeError as exc:
        raise GroqError("bad_output", "Model returned invalid JSON.") from exc
    if not isinstance(parsed, dict):
        raise GroqError("bad_output", "Model output must be an object.")
    return parsed


class GroqClient:
    def __init__(self, http_client: httpx.Client | None = None):
        self._client = http_client

    def _post(self, url: str, headers: dict, payload: dict) -> httpx.Response:
        client = self._client or httpx.Client(timeout=25)
        close = self._client is None
        try:
            last_error: Exception | None = None
            for attempt in range(3):
                try:
                    response = client.post(url, headers=headers, json=payload)
                    if response.status_code in (401, 403):
                        raise GroqError("invalid", "Groq rejected the API key.")
                    if response.status_code == 429:
                        raise GroqError("rate_limited", "Groq rate limit reached.")
                    if response.status_code >= 500 and attempt < 2:
                        time.sleep(0.4 * (2**attempt))
                        continue
                    if response.status_code >= 400:
                        raise GroqError("error", f"Groq returned HTTP {response.status_code}.")
                    return response
                except GroqError:
                    raise
                except httpx.HTTPError as exc:
                    last_error = exc
                    if attempt < 2:
                        time.sleep(0.4 * (2**attempt))
                        continue
            raise GroqError("error", "Could not reach Groq.") from last_error
        finally:
            if close:
                client.close()

    def complete_json(
        self,
        credential: ResolvedCredential,
        system_prompt: str,
        history: list[dict[str, str]],
        user_message: str,
    ) -> dict[str, Any]:
        if not credential.model:
            raise GroqError("error", "No model is configured.")
        url = f"https://api.groq.com/openai/v1/chat/completions"
        payload = {
            "model": credential.model,
            "messages": [
                {"role": "system", "content": system_prompt},
                *[{"role": m["role"], "content": m["content"][:1500]} for m in history],
                {"role": "user", "content": user_message[:4000]},
            ],
            "temperature": 0.2,
            "max_tokens": 1100,
        }
        headers = {"Authorization": f"Bearer {credential.api_key}", "Content-Type": "application/json"}
        response = self._post(url, headers, payload)
        try:
            content = response.json()["choices"][0]["message"]["content"]
        except (ValueError, KeyError, IndexError, TypeError) as exc:
            raise GroqError("bad_output", "Unexpected response shape from Groq.") from exc
        if not isinstance(content, str):
            raise GroqError("bad_output", "Model returned no text.")
        parsed = _extract_json(content)
        reply = parsed.get("reply")
        actions = parsed.get("actions", [])
        if not isinstance(reply, str) or not reply.strip():
            raise GroqError("bad_output", "Model returned an empty reply.")
        if not isinstance(actions, list) or len(actions) > 3:
            raise GroqError("bad_output", "Model returned an invalid action list.")
        clean_actions: list[dict[str, Any]] = []
        seen: set[str] = set()
        for action in actions:
            if not isinstance(action, dict):
                raise GroqError("bad_output", "Action must be an object.")
            tool = action.get("tool")
            args = action.get("args", {})
            if not isinstance(tool, str) or not isinstance(args, dict):
                raise GroqError("bad_output", "Action must contain tool and args.")
            fingerprint = json.dumps({"tool": tool, "args": args}, sort_keys=True, default=str)
            if fingerprint in seen:
                continue
            seen.add(fingerprint)
            clean_actions.append({"tool": tool, "args": args})
        return {"reply": reply.strip()[:4000], "actions": clean_actions}
