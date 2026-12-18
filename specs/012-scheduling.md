# 012 — Scheduling and reminders

## Requirements
Daily planning, task capture, priorities, reminders with snooze/dismiss, quiet hours, rescheduling, missed-task handling and user-approved changes. Use WorkManager for deferrable jobs and appropriate alarm APIs for time-sensitive reminders. Reminders should be user-action-based, never silent phone calls or OS setting changes.

## Implemented
- Backend `tasks`, `reminders`, `daily_schedules`, `notification_preferences` tables; `create_task`, `complete_task`, `list_today` tools; Schedule Agent parsing "remind me to X at 7 pm tomorrow"; local deterministic day-plan suggestion when asked to plan the day; `daily_schedules` supported by schema and planner helper.
- Android `ScheduleScreen`: add task (optional due presets: no reminder, in 1 hour, today 7 PM, tomorrow 9 AM), complete task, pending/done lists, high-priority labels and past-due colouring. Local offline assistant parses task add/complete and "plan my day".
- `ReminderScheduler` schedules a WorkManager one-time worker for a due task; `ReminderWorker` shows a high-importance notification with Snooze 10 min and Dismiss actions via `ReminderActionReceiver`. Channel is `aura_reminders`; notification permission is requested on Android 13+. Reminder id is derived from the task id to avoid duplicates; rescheduling a task replaces its unique work.
- Tasks are in the sync queue (`tasks` table) and reminders remain local; server actions are mirrored into Room with `synced = 1`.
- Incoming-call-style full-screen UI is not implemented; the reminder is a standard high-priority notification with actions, which is honest and permission-compliant.

## Not implemented / unverified
- Automatic hydration reminders, quiet hours enforcement for notifications, in-app reschedule/missed-task recovery workflow, exact alarm scheduling (AlarmManager), reboot restoration tests, duplicate-alert tests and device notification testing. The Schedule screen was compiled but not opened in the emulator smoke run; the Android 13+ notification permission prompt was exercised during onboarding.
- WorkManager initial delay is inexact under Doze; reminders are not guaranteed to the minute.
