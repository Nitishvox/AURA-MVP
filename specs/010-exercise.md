# 010 — Exercise and recovery

## Requirements
Support walking, running, cycling, bodyweight exercises, strength training, yoga, stretching/mobility and rest. Record type, duration and intensity. Use WHO adult guidance (150–300 minutes moderate activity weekly and strength on two or more days) as general reference material, never as an individual prescription. Never shame missed activity; respect illness, injury, disability and recovery.

## Implemented
- Backend `exercise_logs`, `log_exercise` tool, Exercise Agent parsing "I went for a 30 minute walk", "did 45 minutes of yoga", "worked out for an hour" (default 30 minutes with a notice when duration is missing), weekly activity totals, activity score based on a 150-minute weekly reference, and `data/health-references/who-activity.json` served by `/api/v1/wellness/references` with source URL, publication date, version, age group, recommendations and safety notes.
- Android `ExerciseScreen`: activity chips (walking, running, cycling, strength, bodyweight, yoga, stretching/mobility, other), intensity (light, moderate, vigorous), duration form, weekly total against 150 minutes, today's logs, and a note that guidance is general.
- Local assistant supports walk/run/cycle/yoga/strength phrases and logs exercise offline.
- The wellness screen distinguishes missing logs ("not logged") from actual inactivity and only suggests a walk; it does not shame.

## Not implemented
- Rest/recovery logging, strength-days tracking, Health Connect exercise import, personalised injury/disability restrictions, reminders and monthly analytics.
