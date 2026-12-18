"""Versioned SQL migrations with a schema_migrations ledger."""
from __future__ import annotations

from pathlib import Path

from app.config import Settings
from app.database.connection import connection

MIGRATIONS_DIR = Path(__file__).resolve().parents[2] / "migrations"


def run_migrations(settings: Settings, migrations_dir: Path | None = None) -> list[str]:
    directory = migrations_dir or MIGRATIONS_DIR
    applied_now: list[str] = []
    with connection(settings) as conn:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS schema_migrations (
                version TEXT PRIMARY KEY,
                applied_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
            )
            """
        )
        conn.commit()
        done = {row["version"] for row in conn.execute("SELECT version FROM schema_migrations")}
        for path in sorted(directory.glob("*.sql")):
            version = path.stem
            if version in done:
                continue
            sql = path.read_text(encoding="utf-8")
            try:
                conn.executescript(f"BEGIN;\n{sql}\nINSERT INTO schema_migrations(version) VALUES ('{version}');\nCOMMIT;")
            except Exception:
                conn.rollback()
                raise
            applied_now.append(version)
    return applied_now
