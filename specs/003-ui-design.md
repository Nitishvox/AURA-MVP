# 003 — UI design

## Direction
Dark navy/purple glass interface with mint, violet, blue, pink and amber accents, plus a light theme and a system option. Backgrounds use soft radial glows; cards use gradient glass fills and thin borders. Typography is the default sans-serif with a clear display/title/body scale. Motion is limited to a screen crossfade and animated score rings.

## Navigation
- Five bottom-bar tabs: Home, Assistant, Progress, Wellness, Settings. The bar shows only on tabs.
- Secondary screens are full-screen overlays with a back button: Food, Hydration, Movement, Sleep, Learning, Schedule, Research.
- System back closes an overlay first, then returns to Home.

## Screens
- Onboarding — wordmark, value statement and a single start action.
- Home — greeting, overall life score ring, health tiles, quick water buttons, today's tasks, study chart, talk-to-AURA card.
- Assistant — conversation list, empty-state suggestions, text input, send, voice input button (Android speech recognition), voice reply toggle, server audio with system TTS fallback, clear chat, and a status banner when not signed in.
- Progress — overall score, per-area score bars, weekly study and movement charts, links to Learning and Schedule.
- Wellness — wellness score, hydration/activity overview, quick water logging, entries to Food, Hydration, Movement, Sleep, Schedule, Learning and Research.
- Settings — name, theme, server URL, account (register/sign in/sign out), sync status and manual sync, and the 25-slot credential vault with add, activate, test and delete. Secrets are masked and never shown again.
- Food — searchable regional catalogue with filters, meal picker, quantity, estimate labels and today's logs.
- Hydration — daily goal, glass size, reminder/quiet-hour preferences, clinician fluid limit and log history.
- Movement — activity type, intensity, duration, weekly total and WHO-based weekly progress.
- Sleep — last sleep, 7-day chart, duration and optional self-reported quality.
- Learning — weekly study chart, log form and session history.
- Schedule — task list, add task with optional reminder time, complete task, local notification permission.
- Research — search field, answers, clickable sources and error state.

## Accessibility and empty states
Buttons use 46–56 dp heights, inputs are labelled, and colour is paired with text. Empty states explain the next step. Several composite screens (colour contrast in the light theme, small-screen layout, TalkBack labels) have not been audited on a device.
