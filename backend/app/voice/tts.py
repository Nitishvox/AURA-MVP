"""Server-side Inworld Realtime TTS-2 Flash proxy. Credentials stay on the server."""
from __future__ import annotations

import base64
import re

import httpx

from app.config import Settings

INWORLD_TTS_URL = "https://api.inworld.ai/tts/v1/voice"
MAX_TEXT_LENGTH = 600
URL_RE = re.compile(r"https?://\S+")
MARKDOWN_RE = re.compile(r"[*_`#>]+")


class TTSNotConfigured(Exception):
    pass


class TTSError(Exception):
    pass


def prepare_speech_text(text: str) -> str:
    """Make reply text sound natural when spoken and fit the provider limit."""
    cleaned = URL_RE.sub("link", text or "")
    cleaned = MARKDOWN_RE.sub(" ", cleaned)
    cleaned = " ".join(cleaned.split())
    if len(cleaned) <= MAX_TEXT_LENGTH:
        return cleaned
    cut = cleaned[: MAX_TEXT_LENGTH - 1]
    boundary = max(cut.rfind(". "), cut.rfind("! "), cut.rfind("? "))
    if boundary >= MAX_TEXT_LENGTH // 2:
        cut = cut[: boundary + 1]
    elif " " in cut:
        cut = cut.rsplit(" ", 1)[0]
    return cut.rstrip(" ,;:-") + "…"


def synthesize_speech(
    text: str,
    settings: Settings,
    voice: str | None = None,
    http_client: httpx.Client | None = None,
    api_key: str | None = None,
    model: str | None = None,
) -> dict:
    """Synthesize speech. api_key/model may come from the user's active Inworld vault slot."""
    spoken = prepare_speech_text(text)
    if not spoken:
        raise TTSError("Text is required.")
    effective_key = (api_key or settings.inworld_api_key or "").strip()
    if not effective_key:
        raise TTSNotConfigured("The voice service is not configured on this server. Use the device voice.")
    voice_id = (voice or settings.inworld_voice).strip()[:40] or "Sarah"
    effective_model = (model or settings.inworld_model).strip() or settings.inworld_model
    payload = {
        "text": spoken,
        "voiceId": voice_id,
        "modelId": effective_model,
        "audioConfig": {"audioEncoding": "MP3", "sampleRateHertz": 24000},
    }
    headers = {"Authorization": f"Basic {effective_key}", "Content-Type": "application/json"}
    client = http_client or httpx.Client(timeout=20)
    close_client = http_client is None
    try:
        response: httpx.Response | None = None
        last_network_error: httpx.HTTPError | None = None
        for attempt in range(2):
            try:
                response = client.post(INWORLD_TTS_URL, headers=headers, json=payload)
            except httpx.HTTPError as exc:
                last_network_error = exc
                if attempt == 0:
                    continue
                raise TTSError("Could not reach the voice service. Use the device voice.") from exc
            # One retry for a temporary server error. Quota and auth errors are never retried.
            if response.status_code >= 500 and attempt == 0:
                continue
            break
        if response is None:
            raise TTSError("Could not reach the voice service. Use the device voice.") from last_network_error
        if response.status_code in (401, 403):
            raise TTSError("The voice service rejected the API key. Check it in Settings.")
        if response.status_code == 429:
            raise TTSError("The voice service is rate limited. Use the device voice for now.")
        if response.status_code != 200:
            raise TTSError("Voice service is unavailable. Use the device voice.")
        data = response.json()
        audio = data.get("audioContent")
        if not audio:
            raise TTSError("Voice service returned no audio. Use the device voice.")
        try:
            base64.b64decode(audio, validate=True)
        except (ValueError, TypeError) as exc:
            raise TTSError("Voice service returned invalid audio. Use the device voice.") from exc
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
