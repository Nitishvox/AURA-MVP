# 002 — Android architecture

## Stack
Kotlin 2.0.21, Jetpack Compose (BOM 2024.10.01), Material 3, Room 2.6.1 with KSP, WorkManager 2.9.1, Coroutines, `HttpURLConnection` JSON client, Android Keystore (AES-GCM) for session tokens. compileSdk/targetSdk 34, minSdk 26, JDK 17, Gradle 8.9, AGP 8.7.3.

## Modules
- `app` — `MainActivity`, `AuraApp`, `AppContainer` (manual DI), `AuraViewModel`, `SyncManager`, `SyncWorker`, `LocalAssistant`.
- `core/common` — shared models, `Scoring`, `TimeUtils`, generated `FoodCatalog`.
- `core/design-system` — `AuraTheme`, glass components, charts, bottom bar.
- `core/database` — Room entities, DAOs, `AuraDatabase`, `AuraRepository`, sync models.
- `core/security` — `TokenStore` (Keystore-backed session storage).
- `core/network` — `AuraApiClient`, API models.
- `core/voice` — `VoiceController` (MediaPlayer for server audio, system TTS fallback).
- `core/notifications` — notification channel, reminder scheduler/worker/receiver.
- `feature/*` — onboarding, dashboard, assistant, progress, learning, wellness, food, hydration, exercise, sleep, schedule, research, settings.

## State and data flow
Single `AuraViewModel` exposes `StateFlow<AuraUiState>`. Room flows update today/week views; `repo.metricsFrom(...)` mirrors backend scoring. Screens are stateless and receive data plus callbacks. Navigation uses `rememberSaveable` tab/overlay state with `BackHandler` (no Navigation Compose).

## Offline behaviour
Manual and voice-text logs write to Room with `synced = 0`. `SyncWorker` (periodic 30 min + quick sync after writes when signed in) calls `POST /api/v1/sync/push`. Server-mirrored assistant actions are inserted with `synced = 1`. `LocalAssistant` handles logging, tasks, plans and summaries when no token exists or the server fails.
