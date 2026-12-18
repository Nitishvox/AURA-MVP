# 011 — Sleep and health

## Requirements
Record sleep and wake times, duration, consistency, user-entered quality and optional Health Connect records. Show weekly and monthly trends. Never diagnose sleep disorders or invent sleep stages.

## Implemented
- Backend `sleep_logs`, `log_sleep` tool, Sleep Agent parser ("I slept 7 hours", optional quality words), duration validation (30–960 minutes), quality 1–5 self-report, sleep score and balanced wellness score.
- Android `SleepScreen`: latest sleep, 7-day duration chart, hours + optional minutes form, self-reported quality 1–5, recent logs, and an explicit note that Health Connect import is not enabled and that logs are self-reported. No sleep-stage claims.
- Local assistant logs sleep offline, including a statement that the record is self-reported and not a medical assessment.
- `health_observations` table exists in the schema for future consented observations. `data/health-references/wellness-safety.json` stores safety notes served with the WHO reference.

## Not implemented
- Health Connect integration (permissions, read of sleep/exercise), consent UI, sleep/wake timestamp pairing, consistency metric, monthly trends and medical disclaimers beyond the UI notes above. No diagnosis or sleep-stage inference is attempted.
