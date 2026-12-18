-- Cache research results per user so repeated questions do not spend provider credits.
CREATE TABLE IF NOT EXISTS research_cache (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    query_key TEXT NOT NULL,
    provider TEXT NOT NULL,
    results_json TEXT NOT NULL,
    created_at TEXT NOT NULL,
    UNIQUE(user_id, query_key)
);
