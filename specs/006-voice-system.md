# 006 — Voice system

## Input
Android speech recognition via `RecognizerIntent` (`ACTION_RECOGNIZE_SPEECH`) in `AssistantScreen`, started by the voice button. It requests `en-IN`, up to 3 results, and the first non-blank recognised text is sent as the user message. `RECORD_AUDIO` permission is requested at runtime. The same screen always has a text field, so the user can write messages instead of speaking. If recognition is cancelled, fails or no speech service is installed, a hint is shown with a "Type instead" action that focuses the text field. No continuous background recording exists. The voice button uses a custom microphone glyph with a pulse ring that reflects the current state.

## Output
1. Android splits the reply into short chunks (500 characters or less, at sentence or word boundaries) and sends each chunk to `POST /api/v1/voice/tts` when signed in.
2. Server validates the text (blank text is rejected with 422), cleans it for speech (links become "link", markdown marks are removed, text is limited to 600 characters at a sentence or word boundary), then resolves the user's active Inworld vault credential (slots 1–25, provider `inworld`) or falls back to `INWORLD_API_KEY`. It calls Inworld `https://api.inworld.ai/tts/v1/voice` with model `inworld-tts-2-flash` (or the slot model), voice `Sarah` (configurable), and MP3 24 kHz output.
3. One retry is made for a network error or a 5xx response. Auth (401/403), rate-limit (429) and other errors are not retried and return a clear message. The audio payload must be valid base64.
4. `VoiceController` plays returned MP3 bytes through `MediaPlayer` in cache, releases safely on completion or error, and deletes the temporary file. Clips play in order; if a clip cannot be fetched from the server, the client falls back to Android `TextToSpeech` for that chunk. If TTS also fails the text reply remains visible. No logged record depends on voice success.
5. While a reply is playing, a status line shows that AURA is speaking. A new message or a tap on stop interrupts speech immediately.

## Interruption and states
`AssistantScreen` tracks IDLE, LISTENING, THINKING and SPEAKING. Tapping the voice button or stop while speaking calls `voice.stop()` immediately, clears pending callbacks and cancels the current response in the UI. Submitting a new message (typed or spoken) stops any reply that is still being spoken. Stale playback completions are ignored through a speech token.

## Privacy
Raw audio is never uploaded or stored by AURA. Spoken reply text is not written to server logs or the database. The TTS key stays on the server; the Android app has no provider credentials.

## Not implemented / unverified
The emulator has no microphone and no audio output, so microphone input and audible playback are not verified. Server TTS with a live Inworld key is not verified (no key configured); only text preparation, error/retry paths (pytest) and the app's fallback flow were exercised. Streaming audio chunks are not implemented; playback starts after each complete short clip arrives.
