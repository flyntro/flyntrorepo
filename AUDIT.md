# Audit 2026-12-11 (web + Android + backend)

Owner's request (2026-12-11): check both apps for bugs, improvements, performance, stability and other problems and fix them.
If the session stops (5-hour usage limit), a scheduled task wakes it every 2 hours; it continues with the first unchecked area below.
When everything is checked: disable that scheduled task (update_trigger enabled=false) and tell the owner in Albanian.

## Areas
- [ ] W1 Web: all emulator tests pass (flytest, chat-e2e, start-e2e, photos-e2e, unfriend-e2e, admin, admin-e2e, fakes)
- [ ] W2 Web: console errors / exceptions in every flow (Playwright run with error capture)
- [ ] W3 Web: auth + gates (mail, device, location, ban), delete account
- [ ] W4 Web: FLY + chats (listeners, timers, transactions, read receipts)
- [ ] W5 Web: profile, photos, gallery, chat photos
- [ ] W6 Web: settings, chats page, chat menu, filters
- [ ] W7 Web: admin panel
- [ ] W8 Web: globe + render loop performance, memory, battery
- [ ] W9 Web: service worker, auto-update, offline, desktop/404/legal pages
- [ ] A1 Android: build, unit tests, lint
- [ ] A2 Android: Play vitals crashes / ANRs
- [ ] A3 Android: AppModel (state, coroutines, listeners, lifecycle)
- [ ] A4 Android: Fly.kt + chat doc parity with the web
- [ ] A5 Android: UI (Panels, Screens, Widgets, AdminUi)
- [ ] A6 Android: OpenGL renderer performance, on-demand drawing
- [ ] A7 Android: location, photos, permissions, process death
- [ ] B1 Backend: firestore.rules
- [ ] B2 Backend: photos worker

## Fixed
(filled in as fixes land)
