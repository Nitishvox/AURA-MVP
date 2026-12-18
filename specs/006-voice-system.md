# 006 — Voice system

## Input
Android speech recognition via `RecognizerIntent` (`ACTION_RECOGNIZE_SPEECH`) in `AssistantScreen`, started by the voice button. `RECORD_AUDIO` permission is requested at runtime. If recognition is unavailable or fails, a hint is shown and the user can type instead. No continuous background recording exists.

## Output
1. Android sends the reply text to `POST /api/v1/voice/tts` when signed in.
2. Server resolves the user's active Inworld vault credential (slots 1–25, provider `inworld`) or falls back to `INWORLD_API_KEY`, then calls Inworld `https://api.inworld.ai/tts/v1/voice` with model `inworld-tts-2-flash` (or the slot model), voice `Sarah` (configurable), and MP3 24 kHz output.
3. `VoiceController` plays returned MP3 bytes through `MediaPlayer` in cache and deletes the temporary file after playback.
4. On any server or network failure the client falls back to Android `TextToSpeech`; if TTS also fails the text reply remains visible. No logged record depends on voice success.

## Interruption and states
`AssistantScreen` tracks IDLE, LISTENING, THINKING and SPEAKING. Tapping the voice button or stop while speaking calls `voice.stop()` immediately, clears pending callbacks and cancels the current response in the UI. New speech input stops playback and submits the new text.

## Privacy
Raw audio is never uploaded or stored by AURA. Spoken reply text is not written to server logs or the database. The TTS key stays on the server; the Android app has no provider credentials.

## Not implemented / unverified
Voice interruption and fallback were not exercised on a real device or microphone. Streaming audio chunks are not implemented; playback starts after the complete short clip arrives.
