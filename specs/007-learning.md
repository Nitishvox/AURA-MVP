# 007 — Learning intelligence

## Requirements
Track subjects, topics, study sessions, time and weekly progress. Support natural input such as "I studied Python for two hours and completed inheritance" and convert it into a structured, editable record. Show weekly charts and streaks; suggest plans and missed-task recovery.

## Implemented
- Backend: `learning_sessions` and `learning_goals` tables; `log_study_session` tool; deterministic Learning Agent parser for "studied X for N hours/minutes [and completed topic]" and no-subject prompts; `get_learning_summary` tool; study totals included in life score and daily summary.
- Android: `LearningScreen` with weekly bar chart, today/week totals, subject/topic/minutes form, validation and recent session list. Local offline parser mirrors the study patterns and logs with `synced = 0`. Server tool calls are mirrored into Room with `synced = 1`.
- Assistant responses label the log and keep the topic.

## Not implemented
- Courses and `learning_tasks` UI, goal editing, streaks, monthly charts, explicit missed-task recovery suggestions and AI-generated multi-week study plans.
- Session editing/deletion UI.
