# Audit 2026-12-11 (web + Android + backend)

Owner's request (2026-12-11): check both apps for bugs, improvements, performance, stability and other problems and fix them.
If the session stops (5-hour usage limit), a scheduled task (`trig_0139WaZ7xw7J9bvxKZadfU9N`, every 2 hours) wakes it; it continues with the first unchecked area below. **Done 2026-12-11: every area checked, the scheduled task is disabled.**
When everything is checked: disable that scheduled task (update_trigger enabled=false) and tell the owner in Albanian.

## Areas
- [x] W1 Web: all emulator tests pass (flytest, chat-e2e, start-e2e, photos-e2e, unfriend-e2e, admin, admin-e2e, fakes)
- [x] W2 Web: console errors / exceptions in every flow (Playwright run with error capture)
- [x] W3 Web: auth + gates (mail, device, location, ban), delete account
- [x] W4 Web: FLY + chats (listeners, timers, transactions, read receipts)
- [x] W5 Web: profile, photos, gallery, chat photos
- [x] W6 Web: settings, chats page, chat menu, filters
- [x] W7 Web: admin panel
- [x] W8 Web: globe + render loop performance, memory, battery
- [x] W9 Web: service worker, auto-update, offline, desktop/404/legal pages
- [x] A1 Android: build, unit tests, lint
- [x] A2 Android: Play vitals crashes / ANRs
- [x] A3 Android: AppModel (state, coroutines, listeners, lifecycle)
- [x] A4 Android: Fly.kt + chat doc parity with the web
- [x] A5 Android: UI (Panels, Screens, Widgets, AdminUi)
- [x] A6 Android: OpenGL renderer performance, on-demand drawing
- [x] A7 Android: location, photos, permissions, process death
- [x] B1 Backend: firestore.rules
- [x] B2 Backend: photos worker
- [x] P1 Publish: `firestore.rules` deployed 2026-12-11 (Firebase MCP, verified with `firebase_get_security_rules`), `./bump-version.sh`, commit, push both branches (Android 1.20.24 goes to Play alpha by itself)
- [x] P2 Photos worker deployed 2026-12-11 (Cloudflare API; the live script was checked to be the previous version first, the new one matches `photos-worker/worker.js` byte for byte, cron `17 * * * *` and the D1 binding kept; live check: 401 without sign-in, CORS preflight 204)

## Fixed
**Backend**
- `firestore.rules` chats: each person changes only their own part (`ownPartOnly`, `flyStep`): before, a member could write messages, "seen" or "left the chat" in the other person's name, and fake messages could unlock chat photos. A new chat doc holds only `members`, `fly`, `updatedAt`. Reports: only trusted accounts, only the 4 known fields. New test `tests/chat-rules.mjs` (24 checks); flytest, fakes, admin all pass.
- Photos worker: Google keys swapped in whole (a request running during a key refresh never sees half a list); uploads whose `content-length` is too big are refused before the body is read.

**Web**
- City lookup cached per ~2 km cell (`flyntro_geocell`) and retried once after 429/5xx; fewer BigDataCloud calls (it bans addresses that overuse its free client API).
- Nothing is drawn while a full page (phone chat, Chats, Settings, Profile, Admin, gallery) covers the globe; the contrail no longer allocates every frame; profile-photo blob URLs are freed (LRU 150); the map worker's blob URL is freed.
- Chat bubbles without backdrop blur (looks the same, scrolls faster on phones).
- Time zone lookup: one request per city at a time; a 429 is not parsed as an answer.
- `sw.js`: the version check (`version.json?t=…`) is no longer stored in the cache on every check.
- Location help text names the real site (was flyntro.github.io); legal pages: "Delete account" is in Settings (the gear), not the removed person button; privacy.html lists the city cache.

**Android (1.20.24)**
- **Crash at start on Android 8.0/8.1** fixed (`layoutInDisplayCutoutMode` only on Android 9+, theme item `tools:targetApi="27"`).
- Camera photos on Android 8.x turned by their EXIF orientation; FLAG_SECURE uses `LocalActivity`.
- City lookup cached per ~2 km cell + one retry after 429/5xx (same as the web); `Places.forgetCell` on Delete account.
- Globe not drawn under any full page (`coversGlobe()`), drawn at once when the page closes; `dispose()` runs once and drops pending callbacks.
- Lint: 0 errors (was 4); unit tests pass; Play vitals: no crashes or ANRs reported.

**Tests**
- `tests/geo-mock.cjs` fakes BigDataCloud + Open-Meteo in every browser test (the sandbox address was banned by BigDataCloud).
