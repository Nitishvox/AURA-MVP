from __future__ import annotations

from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.security import rate_limit

ROOT = Path(__file__).resolve().parents[2]


@pytest.fixture
def aura(tmp_path):
    rate_limit._auth_limiter._hits.clear()
    rate_limit._limiter._hits.clear()
    settings = Settings(
        env="test",
        database_path=str(tmp_path / "test.db"),
        data_dir=str(ROOT / "data"),
        jwt_secret="test-jwt-secret-not-for-production",
        vault_passphrase="test-vault-passphrase",
        access_token_minutes=60,
        groq_api_key=None,
        inworld_api_key=None,
        tavily_api_key=None,
    )
    app = create_app(settings)
    with TestClient(app) as client:
        client.app_instance = app
        yield client, settings


def register(client: TestClient, email: str = "alex@example.com", name: str = "Alex", password: str = "AuraPass123!") -> dict:
    response = client.post(
        "/api/v1/auth/register",
        json={"email": email, "password": password, "name": name, "timezone": "Asia/Kolkata"},
    )
    assert response.status_code == 201, response.text
    body = response.json()
    return {
        "headers": {"Authorization": f"Bearer {body['access_token']}"},
        "user": body["user"],
        "token": body["access_token"],
    }
