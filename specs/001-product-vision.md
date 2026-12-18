# 001 — Product vision

## Purpose
AURA (Autonomous Personal Intelligence & Life Management) is an Android-first personal assistant for learning, food, hydration, movement, sleep, scheduling, research and personal analytics. It understands a request, keeps reliable records, plans useful actions and executes only actions the user has authorised.

## Principles
1. Privacy first: credentials stay on the server; health data stays out of ordinary logs.
2. Local first: logging works offline and syncs when the server is available.
3. Explicit permissions: every tool call is validated against `agent_permissions` and audited.
4. Honest data: nutrition values are labelled as estimates; missing data is not treated as inactivity.
5. Replaceable parts: custom agent orchestration, provider abstractions and a versioned SQL schema.

## MVP scope (v0.1)
Android app with five tabs (Home, Assistant, Progress, Wellness, Settings) and secondary screens (Food, Hydration, Movement, Sleep, Learning, Schedule, Research). FastAPI backend with SQLite, encrypted 25-slot key vault, Groq assistant with local fallback, Inworld TTS proxy, DuckDuckGo/Tavily research and sync. Rust workspace with four zero-dependency crates.

## Implementation status
Implemented in this repository as an MVP. Live provider calls (Groq, Inworld, Tavily), a physical Android device run, Health Connect, Rust JNI/UniFFI bridge, OpenTelemetry export and full release hardening are **not** completed. See `014-testing-release.md`.
