"""Server-side Inworld Realtime TTS-2 Flash proxy. Credentials stay on the server."""
from __future__ import annotations

import base64

import httpx

from app.config import Settings

INWORLD_TTS_URL = "https://api.inworld.ai/tts/v1/voice"
MAX_TEXT_LENGTH = 600


class TTSNotConfigured(Exception):
    pass


class TTSError(Exception):
    pass


def synthesize_speech(
    text: str,
    settings: Settings,
    voice: str | None = None,
    http_client: httpx.Client | None = None,
    api_key: str | None = None,
    model: str | None = None,
) -> dict:
    """Synthesize speech. api_key/model may come from the user's active Inworld vault slot."""
    text = " ".join(text.split())
    if not text:
        raise TTSError("Text is required.")
    if len(text) > MAX_TEXT_LENGTH:
        text = text[: MAX_TEXT_LENGTH - 1].rsplit(" ", 1)[0] + "…"
    effective_key = (api_key or settings.inworld_api_key or "").strip()
    if not effective_key:
        raise TTSNotConfigured("The voice service is not configured on this server. Use the device voice.")
    voice_id = (voice or settings.inworld_voice).strip()[:40] or "Sarah"
    effective_model = (model or settings.inworld_model).strip() or settings.inworld_model
    payload = {
        "text": text,
        "voiceId": voice_id,
        "modelId": effective_model,
        "audioConfig": {"audioEncoding": "MP3", "sampleRateHertz": 24000},
    }
    headers = {"Authorization": f"Basic {effective_key}", "Content-Type": "application/json"}
    client = http_client or httpx.Client(timeout=20)
    close_client = http_client is None
    try:
        response = client.post(INWORLD_TTS_URL, headers=headers, json=payload)
        if response.status_code != 200:
            raise TTSError("Voice service is unavailable. Use the device voice.")
        data = response.json()
        audio = data.get("audioContent")
        if not audio:
            raise TTSError("Voice service returned no audio. Use the device voice.")
        base64.b64decode(audio, validate=True)
        return {
            "audio_base64": audio,
            "mime_type": "audio/mpeg",
            "model": data.get("usage", {}).get("modelId", effective_model),
            "voice": voice_id,
        }
    except httpx.HTTPError as exc:
        raise TTSError("Could not reach the voice service. Use the device voice.") from exc
    finally:
        if close_client:
            client.close()
