# 009 — Hydration intelligence

## Requirements
Record intake in millilitres, configurable glass sizes, manual and voice logging, configurable reminders, sleep-aware quiet hours, clinician-provided fluid restrictions, no universal fixed water target and no excessive intake recommendations.

## Implemented
- Backend `hydration_preferences` and `water_logs` tables, `log_water` tool, Hydration Agent, hydration score (goal progress capped at 100) and `effectiveWaterGoalMl = min(daily_goal, fluid_restriction)` when a restriction exists. The server warns when a restriction is set and still respects it.
- Android `HydrationScreen`: daily goal (250–6000 ml), glass size (50–1000 ml), optional clinician fluid limit (0–10000 ml), reminder toggle, quiet start/end, progress bar, quick glass and +500 ml buttons, and today's log list.
- The default goal is an editable personal preference (2000 ml), not a medical prescription. The UI states that plain water is tracked and total fluid is not distinguished in this MVP.
- Both manual logging, the local assistant and the ViewModel block entries that would exceed the clinician limit and show a clear message; nothing is saved. The same restriction is pushed to the backend when signed in.
- Settings are persisted in Room and pushed with `PUT /api/v1/wellness/preferences` after save, sign-in or assistant sync trigger.

## Not implemented / unverified
- Automatic hydration reminder notifications are not implemented. Reminder and quiet-hour preferences are stored and synced, and task reminders exist separately. Quiet hours are not yet applied to any hydration notification.
- Voice logging via microphone depends on the Assistant screen's speech input, which was not device-tested.
- Distinguishing total fluid from plain water is not implemented.
