# 013 — Storage and performance

## Budget (target, not yet measured on device)
| Area | Target |
|---|---|
| APK and native libraries | 40 MB |
| Database and indexes | 30 MB |
| Voice cache | 20 MB |
| Food image cache | 30 MB |
| Other media | 20 MB |
| Logs and temp data | 10 MB |
| Reserved | 50 MB |
| **Total** | **200 MB** |

## Current measurements
- Debug APK from `:app:assembleDebug`: about **9.6 MB** (debug build only; release App Bundle not built or measured). Installed and smoke-run on an API 34 x86_64 emulator.
- Local food catalogue: 100 items embedded in Kotlin and backend seed; no food images are bundled yet.
- Temp TTS files are deleted after playback; `VoiceController` writes only short MP3 clips to cache.
- Rust workspace: four zero-dependency crates (`aura-core`, `aura-compression`, `aura-data-processing`, `aura-storage-utils`) with unit tests for validation, bounded compression/budget planning, data processing and cache eviction. They are not yet linked to Android through JNI/UniFFI.

## Performance engineering
- Network and AI calls run off the main thread (`Dispatchers.IO`, coroutines); Room queries return flows.
- Offline logging writes directly to Room without network dependency.
- Single periodic sync worker (30 min, network-constrained) plus quick one-time sync after writes; no always-running agents. Sync pushes pending records in batches of 100, then pulls saved records from the server and inserts missing ones locally with `INSERT OR IGNORE` (existing local rows are kept).
- Image cache and media pipeline are not implemented (no remote images yet).
- Backup/restore tests and migration tests are not implemented.

## Not measured
Cold start, frame rate, RAM, battery, CPU, database growth, real device storage total and release APK/AAB size. All remain to be measured as part of release hardening.
