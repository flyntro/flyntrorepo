# Flyntro – project memory (for Claude Code and humans)

Read this first in every new session. Keep it up to date: when you finish a piece of work, update **Status**, **Decisions** or **TODO** below in the same commit.

## Who and how
- The owner speaks **Albanian** – reply in Albanian, short and practical. The app itself is **US English** (miles, English texts).
- Owner works mostly from a phone; they send screenshots. Check changes at phone size (about 420x800).

## Rules (must follow)
1. **Legal pages stay current.** Any change touching accounts, stored data, permissions, third-party services (CDNs, APIs, analytics, ads, databases), age rules, moderation or user content → update `terms.html` and `privacy.html` **in the same commit**, then set the same new date in both "Last updated" lines and in `LEGAL_VERSION` (in `index.html`).
2. **Account creation requires both boxes:** 18+ and agreement to Terms of Service + Privacy Policy.
3. **Publishing:** push to **both** `claude/new-session-9obd4f` and `main`. GitHub Pages serves `main` (`/ (root)`). Command:
   `git push -q origin claude/new-session-9obd4f && git push -q origin HEAD:main`
4. Commit messages end with the attribution lines given by the session reminder.
5. Never put secrets (API keys, passwords) in the repo. A Firebase **web** config is public by design, but protect data with Firestore security rules.
6. Don't open pull requests unless asked.

## Architecture (all in `index.html`)
Single file: HTML, CSS, then one `<script type="module">` (Three.js from CDN, topojson from jsDelivr).

| Area | Where to look (search for) |
|---|---|
| CSS tokens, layout | `:root{--line…}`, `.sheet` (chat), `.overlay`/`.intro` (start screen), `.rmodal` (report) |
| Icons | `const IC = {…}` and `icon(name)` |
| Start flow | overlay: login/sign-up if signed out, loader if signed in; `enterApp()` (end of script) opens the globe when the map is ready |
| Accounts | `FIREBASE_CONFIG`, `LEGAL_VERSION`, `Auth`, `authUI()` |
| Saved data | `SKEY` (per account), `save = {pref, countries, friends, flights, chats, blocked, reports}`, `persist()` |
| People (demo profiles) | `const P = [[gender,name,age,city,country,lat,lng,skin,hair,bio],…]`, `people` |
| Match filters | `save.filters` (ageMin/ageMax/mode all|only|except/countries), `passes()`, `pickPerson()` (returns null if nobody matches), `openFilters()` (modal `#fmodal`) |
| Chat | `openChat`, `renderChat`, `flagImg` (flags from flagcdn.com), `#reportBtn` / `#rDo` (report and block) |
| Globe + shader | `earthMat.onBeforeCompile` (ocean colors, **day/night + sun glint + atmosphere**), land = pure black |
| Time and sun | `syncClock()` (time.now → Cloudflare trace → page Date header), `sunDirection()`, `updateSun()`, sun sprite far in space |
| Map labels | `makeLayer`, `refreshLayer`, `updateLabels` (collision-free, size scales with zoom) |
| Jet model | `buildJet()` (windows on the sides, cockpit glass on top, navy belly), `JET_SCALE` |
| Flight + camera | `startFlight`, `updateFlight`, `camSpec(z)` (near ground: side + above; high: pulled back, north up) |

## Decisions so far
- No backend yet. Accounts are **demo/local** (PBKDF2 hashes in `localStorage`) until `FIREBASE_CONFIG` is set. Chosen backend for launch: **Firebase** (Auth + Firestore, Spark free plan; ~1000 users fits). Alternative: Supabase.
- Time sources must allow browser requests (CORS). `timeapi.io` and `worldtimeapi.org` are blocked, so `time.now` is first.
- Labels scale down when zoomed out and fade near the globe edge so they stay inside the globe.
- The shallow-water outline along coasts was removed on purpose (owner didn't like it).
- Chat is full screen on phones (<900px), side panel on desktop.
- Report and block is **one** button (flag icon in the chat header). Blocked people are never matched again and their chat is deleted.

## Status (last updated 2026-12-01)
Done: globe, flight and cameras, real-time day/night with sun, jet model fixes, smaller jet, full-screen chat, flags in chat, report+block, Terms + Privacy pages, login / create account (18+ and Terms+Privacy), delete account, README + CLAUDE.md, match filters (age range slider + include/exclude countries) in the bottom dock. No "Get started" screen: signed-in users see an opaque loading screen, then the globe opens by itself (map is fetched in parallel with Three.js; preconnect/modulepreload in `<head>`). Account button (top right) opens the account panel (log out, delete account, Terms, Privacy). Chat panel is opaque and has no legal links.

## TODO (next)
- Create the Firebase project, add the web config, switch accounts to Firebase Auth. Update `privacy.html` and `LEGAL_VERSION` first.
- Firestore: user profiles, real chat, security rules. Moderation: store reports server-side.
- Fill `[YOUR CONTACT EMAIL]` in `terms.html` and `privacy.html` (ask the owner which email).
- Camera: owner found the takeoff/landing angle "bad" at times; the current setting is farther and higher. Ask what they want if they complain again.
- Android package (Capacitor/TWA) and Play Store listing (data safety form, content rating, account deletion URL).
- Optional: "unblock" list, night-side city lights.

## How to test (no test suite)
Playwright + Chromium are installed in the cloud sandbox. Serve the folder with a tiny Node/Python HTTP server, open `http://localhost:PORT/` at 420x800, click `#start` ("GET STARTED"), then `#flyBtn`, wait for `#sheet.open`. Syntax check: extract the last `<script>` and run `node --check`. Remember `file://` breaks the Web Crypto and fetch calls.
