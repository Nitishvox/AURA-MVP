"""Pluggable web search providers with source validation, dedupe and a small cache.

Tavily is used when TAVILY_API_KEY is configured. Otherwise AURA uses the
DuckDuckGo Instant Answer API. Neither provider is presented as a complete web
index; research replies show the source links that were actually returned.
"""
from __future__ import annotations

import hashlib
import json
import sqlite3
import uuid
from dataclasses import asdict, dataclass
from datetime import datetime, timedelta, timezone
from typing import Protocol
from urllib.parse import urlparse

import httpx

from app.config import Settings

CACHE_TTL_HOURS = 24


@dataclass(frozen=True)
class SearchResult:
    title: str
    url: str
    snippet: str


class SearchProvider(Protocol):
    name: str

    def search(self, query: str, max_results: int) -> list[SearchResult]: ...


def _valid_public_url(url: str) -> bool:
    try:
        parsed = urlparse(url)
        return parsed.scheme in {"http", "https"} and bool(parsed.netloc) and "." in parsed.netloc
    except ValueError:
        return False


def _dedupe(results: list[SearchResult], max_results: int) -> list[SearchResult]:
    seen: set[str] = set()
    clean: list[SearchResult] = []
    for item in results:
        url = item.url.strip()
        if not _valid_public_url(url):
            continue
        key = url.rstrip("/").lower()
        if key in seen:
            continue
        seen.add(key)
        clean.append(SearchResult(item.title.strip()[:160] or url, url, item.snippet.strip()[:400]))
        if len(clean) >= max_results:
            break
    return clean


class TavilySearchProvider:
    name = "tavily"

    def __init__(self, api_key: str, http_client: httpx.Client | None = None):
        self.api_key = api_key
        self._client = http_client

    def search(self, query: str, max_results: int) -> list[SearchResult]:
        client = self._client or httpx.Client(timeout=12)
        close = self._client is None
        try:
            response = client.post(
                "https://api.tavily.com/search",
                headers={"Authorization": f"Bearer {self.api_key}", "Content-Type": "application/json"},
                json={"query": query, "max_results": max_results, "search_depth": "basic"},
            )
            response.raise_for_status()
            payload = response.json()
            return _dedupe(
                [
                    SearchResult(str(r.get("title", "")), str(r.get("url", "")), str(r.get("content", "")))
                    for r in payload.get("results", [])
                ],
                max_results,
            )
        finally:
            if close:
                client.close()


class DuckDuckGoProvider:
    name = "duckduckgo"

    def __init__(self, http_client: httpx.Client | None = None):
        self._client = http_client

    def search(self, query: str, max_results: int) -> list[SearchResult]:
        client = self._client or httpx.Client(timeout=10)
        close = self._client is None
        try:
            response = client.get(
                "https://api.duckduckgo.com/",
                params={"q": query, "format": "json", "no_html": 1, "skip_disambig": 1},
            )
            response.raise_for_status()
            payload = response.json()
            results: list[SearchResult] = []
            if payload.get("AbstractText") and payload.get("AbstractURL"):
                results.append(
                    SearchResult(payload.get("Heading") or query, payload["AbstractURL"], payload["AbstractText"])
                )
            if payload.get("Answer"):
                results.append(SearchResult(f"Instant answer: {query}", "https://duckduckgo.com/", str(payload["Answer"])))
            for topic in payload.get("RelatedTopics", []):
                if "Topics" in topic:
                    nested = topic["Topics"]
                else:
                    nested = [topic]
                for entry in nested:
                    if entry.get("FirstURL") and entry.get("Text"):
                        title = entry["Text"].split(" - ")[0][:120]
                        results.append(SearchResult(title, entry["FirstURL"], entry["Text"]))
            return _dedupe(results, max_results)
        finally:
            if close:
                client.close()


def _cache_key(query: str) -> str:
    return hashlib.sha256(" ".join(query.lower().split()).encode("utf-8")).hexdigest()


def select_provider(settings: Settings) -> SearchProvider:
    if settings.tavily_api_key:
        return TavilySearchProvider(settings.tavily_api_key)
    return DuckDuckGoProvider()


def research_search(conn: sqlite3.Connection, settings: Settings, user_id: str, query: str, max_results: int = 4) -> dict:
    """Search with the configured provider. Returns cached results for one day."""
    key = _cache_key(query)
    cutoff = (datetime.now(timezone.utc) - timedelta(hours=CACHE_TTL_HOURS)).isoformat()
    cached = conn.execute(
        "SELECT provider, results_json FROM research_cache WHERE user_id = ? AND query_key = ? AND created_at >= ?",
        (user_id, key, cutoff),
    ).fetchone()
    if cached is not None:
        return {"provider": cached["provider"], "results": json.loads(cached["results_json"]), "cached": True}

    provider = select_provider(settings)
    try:
        found = provider.search(query, max_results)
    except (httpx.HTTPError, ValueError, KeyError):
        found = []
    results = [asdict(r) for r in found]
    conn.execute(
        "INSERT INTO research_cache(id, user_id, query_key, provider, results_json, created_at) VALUES (?, ?, ?, ?, ?, ?) "
        "ON CONFLICT(user_id, query_key) DO UPDATE SET provider = excluded.provider, results_json = excluded.results_json, created_at = excluded.created_at",
        (str(uuid.uuid4()), user_id, key, provider.name, json.dumps(results), datetime.now(timezone.utc).isoformat()),
    )
    return {"provider": provider.name, "results": results, "cached": False}
