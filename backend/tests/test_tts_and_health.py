import base64
import json

import httpx
import pytest

from app.config import Settings
from app.voice.tts import TTSError, TTSNotConfigured, synthesize_speech
from tests.conftest import register


class FakeResponse:
    def __init__(self, status_code=200, payload=None):
        self.status_code = status_code
        self._payload = payload or {}

    def json(self):
        return self._payload


class FakeClient:
    def __init__(self, response):
        self.response = response
        self.calls = []

    def post(self, url, headers=None, json=None):
        self.calls.append({"url": url, "headers": headers, "json": json})
        return self.response


def test_inworld_request_shape_and_model():
    audio = base64.b64encode(b"fake-mp3-bytes").decode("ascii")
    fake = FakeClient(FakeResponse(payload={"audioContent": audio, "usage": {"modelId": "inworld-tts-2-flash"}}))
    settings = Settings(env="test", inworld_api_key="BASE64CREDENTIAL", inworld_voice="Sarah")
    result = synthesize_speech("Hello there", settings, http_client=fake)
    assert result["mime_type"] == "audio/mpeg"
    assert result["audio_base64"] == audio
    assert result["model"] == "inworld-tts-2-flash"
    call = fake.calls[0]
    assert call["url"] == "https://api.inworld.ai/tts/v1/voice"
    assert call["headers"]["Authorization"] == "Basic BASE64CREDENTIAL"
    assert call["json"]["modelId"] == "inworld-tts-2-flash"
    assert call["json"]["voiceId"] == "Sarah"
    assert call["json"]["audioConfig"]["audioEncoding"] == "MP3"


def test_missing_key_and_provider_errors():
    settings = Settings(env="test", inworld_api_key=None)
    with pytest.raises(TTSNotConfigured):
        synthesize_speech("Hello", settings)
    settings = Settings(env="test", inworld_api_key="BASE64CREDENTIAL")
    with pytest.raises(TTSError):
        synthesize_speech("Hello", settings, http_client=FakeClient(FakeResponse(status_code=500)))
    with pytest.raises(TTSError):
        synthesize_speech("Hello", settings, http_client=FakeClient(FakeResponse(payload={"audioContent": ""})))


def test_tts_uses_active_inworld_vault_key(aura, monkeypatch):
    client, _ = aura
    auth = register(client)
    secret = "inworld-secret-key-123456"
    put = client.put(
        "/api/v1/credentials/16",
        headers=auth["headers"],
        json={"provider": "inworld", "api_key": secret, "label": "voice"},
    )
    assert put.status_code in (200, 201), put.text
    captured = {}

    def fake_synth(text, settings, voice=None, http_client=None, api_key=None, model=None):
        captured.update(text=text, api_key=api_key, model=model, voice=voice)
        return {"audio_base64": "AAAA", "mime_type": "audio/mpeg", "model": model, "voice": "Sarah"}

    monkeypatch.setattr("app.api.voice_routes.synthesize_speech", fake_synth)
    response = client.post("/api/v1/voice/tts", headers=auth["headers"], json={"text": "Hello"})
    assert response.status_code == 200, response.text
    assert captured["api_key"] == secret
    assert captured["model"] == "inworld-tts-2-flash"
    assert secret not in response.text
    listed = client.get("/api/v1/credentials", headers=auth["headers"])
    assert secret not in listed.text
    slots = {c["slot"]: c for c in listed.json()["credentials"]}
    assert slots[16]["status"] == "healthy"


def test_vault_tts_health_and_invalid_state(aura, monkeypatch):
    client, _ = aura
    auth = register(client)
    secret = "inworld-secret-key-abcdef"
    client.put(
        "/api/v1/credentials/3",
        headers=auth["headers"],
        json={"provider": "inworld", "api_key": secret},
    )

    def failing_synth(*args, **kwargs):
        raise TTSError("Voice service is unavailable. Use the device voice.")

    monkeypatch.setattr("app.api.voice_routes.synthesize_speech", failing_synth)
    response = client.post("/api/v1/voice/tts", headers=auth["headers"], json={"text": "Hello"})
    assert response.status_code == 502
    listed = client.get("/api/v1/credentials", headers=auth["headers"])
    slots = {c["slot"]: c for c in listed.json()["credentials"]}
    assert slots[3]["status"] == "error"
    assert slots[3]["last_error"] == "Voice service is unavailable."
    assert secret not in listed.text


def test_health_references_and_wellness_safety(aura):
    client, _ = aura
    auth = register(client)
    refs = client.get("/api/v1/wellness/references", headers=auth["headers"]).json()
    who = [r for r in refs["references"] if r.get("id") == "who-2020-physical-activity"][0]
    assert "150-300" in " ".join(who["recommendations"])
    assert who["source_url"].startswith("https://www.who.int/")
    assert any("not a personal medical prescription" in n.lower() or "not a diagnosis" in n.lower() for n in who["safety_notes"])
