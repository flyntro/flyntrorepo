# Flyntro native Android app – plan and progress

Goal (owner, 2026-12-02): a **100 % native Android app** (Kotlin) with **every feature of the web app**, nothing left out.
The globe is drawn with **OpenGL ES 3.0** (own renderer). UI in **Jetpack Compose**. Backend: the same Firebase project `flyntro`
(same Auth users, same Firestore data and rules), so web and Android users meet each other.
If a session stops (usage limit), a scheduled task resumes the work every 3 hours (scheduled task id `trig_01CayQrmveKgW3xtcCHu28Vm`, delete it when everything is done): read this file, do the next unchecked items, build, commit, push.

## Build environment (cloud container; /opt is not kept between sessions)
Run `android/setup-sdk.sh` (installs Android command-line tools, platform 35, build-tools 35 into /opt/android-sdk).
Build: `cd android && ./gradlew assembleRelease` (Gradle 9.9.3 wrapper, AGP 9.5.3 with built-in Kotlin 2.5.0, compileSdk 37.1 / targetSdk 37 = Android 17, minSdk 26 = Android 8.0). Output: `android/app/build/outputs/apk/`.
The finished APK is copied to `download/flyntro.apk` (served by GitHub Pages: https://flyntro.github.io/flyntrorepo/download/flyntro.apk).

## Identity
- Package: `com.flyntro.app`, app name **Flyntro**.
- Signing: release keystore `flyntro-release.jks` is **not** in the repo (secret). The owner keeps a copy (sent in chat).
  If the container lost it, ask the owner to upload it again. Without the same key, a new APK cannot update an installed one.
- Firebase Android app registered in project `flyntro`; `android/app/google-services.json` is public config (OK to commit).

## Feature checklist (web app parity)
### Project and build
- [x] Gradle project (Kotlin, Compose, Firebase BoM, Play Services Location, Credential Manager), adaptive icon (ticket logo), fonts (Space Grotesk, DM Sans, Manrope – OFL)
- [x] Release signing, versionCode/versionName, APK builds in the container
### Start, accounts, legal
- [x] Opaque loading screen with the ticket logo until the globe, borders, time sync and location are ready
- [x] Log in / Create account (email + password, 18+ box and Terms + Privacy box required), Forgot password, Continue with Google
- [x] Profile form (first name, age 18–99, woman/man, city from the device location – read only, about-you ≤160, 18+ and Terms on first save)
- [x] Account panel: name/email, edit profile, log out, delete account (profile too), Terms / Privacy links
- [x] Location required: lock screen until allowed; city from GPS (BigDataCloud reverse geocode + Open-Meteo city centre), re-sync on resume; exact position never stored
- [x] Immersive full screen (no status / navigation bar)
### Globe (OpenGL ES)
- [x] Sphere with land texture from world-atlas 50m (signed-distance coastline: black land, blue ocean, darker towards the poles)
- [x] Country borders as lines, stars background
- [x] Real day / night from exact UTC time (time.now → Cloudflare → Date header), sun far in space, sun glint on water, atmosphere rim, dusk glow
- [x] Country names fitted inside each country (size by country, 2 lines for long names, capped ~France size, fixed to the middle, Russia measured across the 180° line), city names by zoom tier, no overlaps
- [x] Explore: drag to spin, pinch to zoom (limits as web), opens on the person's own continent
- [x] People markers (pink / blue dots with pulse ring), demo markers only for the target when signed in
### Flight
- [x] Jet 3D model (same geometry as `buildJet`), JET_SCALE
- [x] Taxi, take-off, cosine climb, cruise, cosine descent, flare, landing roll; long way round for same country / < 760 km
- [x] Contrail ribbon glued to the jet, shrinks during the landing roll
- [x] Camera: north always up, automatic zoom only; one finger orbit/tilt, pinch zoom around the jet, saved per account, double-tap reset
- [x] Status chips (country under the jet / "Over the ocean", climbing / flying / descending with miles, landed), target label
### Meeting people
- [x] Dock: Women / Men / Everyone, Age and countries (dual age slider, all 237 countries with flags and search, only / all except)
- [x] FLY v2 (`Fly.kt`, same protocol as the web): `queue/{uid}` read in small server pages, ask / accept / decline / cancel through `chats/{a_b}.fly` with transactions (pairs are always mutual), pause in the background, new session per search, "Searching… tap to stop"
- [x] TEST: demo profiles (same list, replies, typing) – FLY never shows demos
- [x] No people on the globe (owner); presence every 20 min while visible, "Online" = active in the last 25 min
### Chat
- [x] Full-screen chat: header (avatar, name, age, flag, city, online/offline), bio, Add friend, Fly to someone new
- [x] Real-time messages inside the chat doc (`ChatDoc`: `r.<uid>`, newest 100 per person; old chats: `messages` subcollection, newest 40 + Load earlier), pending dimmed, failed send returns text, ticks ✓ / ✓✓ (seen), seen receipts (debounced)
- [x] Report and block (one button, reasons, blocked never met again, chat removed, report to Firestore)
- [x] Chats list with unread dots, toast for new messages, demo chats kept on the device
### Finish
- [x] Not-a-dating-app wording everywhere, US English
- [x] privacy.html / terms.html mention the Android app (same data) – update LEGAL_VERSION
- [x] Update check: app reads `download/android-version.json` and offers the new APK
- [x] APK delivered to the owner + `download/flyntro.apk` on GitHub Pages

## Status (2026-12-02)
Version 1.0.0 (versionCode 1) is built, signed and published at `download/flyntro.apk`.
Tested in the cloud container: unit tests (flight Pristina→Tokyo, loop flight, pairing hash = web, sun position, jet mesh) and the OpenGL shaders rendered in WebGL2 (same GLSL ES 3.00) – globe, borders, day/night, jet, contrail, marker look like the web app.
**Not yet tested on a real phone** (no emulator here: no KVM). Next: owner installs it and sends screenshots; fix what they report.

## Code map (android/app/src/main/java/com/flyntro/app)
- `gl/World.kt` – flight, camera, explore, contrail (port of S / step / updateFlight)
- `gl/GlobeRenderer.kt` – OpenGL ES 3.0 drawing + all shaders; `gl/JetModel.kt` + `gl/Meshes.kt` – the jet
- `gl/Labels.kt` + `ui/LabelOverlay.kt` – country / city names and the yellow target tag
- `gl/Sun.kt` – time sync and sun direction; `gl/GlobeView.kt` – touch (orbit, pinch, double tap)
- `AppModel.kt` – accounts, profile, location gate, chats (list, chat view, send, seen), presence, update check
- `Fly.kt` – FLY v2 (queue pages, ask / accept / decline / cancel transactions, pause / resume) and `ChatDoc` (messages inside the chat doc); same code paths as the web, checked by `FlyEmulatorTest`
- `ui/*` – Compose screens (start / login, HUD, dock, chat, panels, filters, report, location gate)
- `data/*` – demo people, cities, countries (`assets/countries.json`), saved data per account, location helpers
- Assets: `tools/make-assets.js` builds `land_sdf.bin.gz`, `borders.bin.gz`, `countries.json` from the web code. Note: the build stores `x.gz` assets unpacked as `x`; the renderer reads either.
- Release: `cd android && gradle assembleRelease` (needs `keystore.properties` + `flyntro-release.jks`, not in git), copy to `download/flyntro.apk`, raise `versionCode` in `app/build.gradle.kts` **and** in `download/android-version.json` (the app offers the update when the number is higher).

## 1.1.0 (versionCode 2)
- Target Android 17 (API 37), compileSdk 37.1, all libraries updated; still runs on Android 8.0+.
- Status bar visible again, transparent (only clock and icons over the globe); navigation bar hidden.
- Country / city names and the target tag are drawn inside OpenGL (`gl/LabelSprites.kt`) in the same frame as the globe, so they no longer shake or slide (the old view overlay lagged one frame).

## 1.2.0 (versionCode 3)
- In-app update: the app reads `download/android-version.json`; "Update" downloads `download/flyntro.apk` and installs it with Android's PackageInstaller (needs "Install unknown apps" for Flyntro, asked once; the person confirms; Android checks the same signing key). Account panel: "Check for updates". Code: `Updater.kt`.
- To publish an update: raise `versionCode`/`versionName` in `app/build.gradle.kts`, `./gradlew assembleRelease`, copy the APK to `download/flyntro.apk`, set the same `versionCode` in `download/android-version.json`, push to main.
- Note for a Play Store version: Google Play does not allow `REQUEST_INSTALL_PACKAGES` for self-updates; remove it there (Play updates the app itself).

## 1.3.0 (versionCode 4)
- System bars visible by default (owner): status bar and the gesture / navigation bar are transparent over the globe, so one swipe up leaves the app. "Full screen" in the account panel hides both (remembered, key `fs2`).

## 1.4.0 (versionCode 5)
- New jet (owner's choice): a mid-size business jet of the Hawker 800XP type, measured from a telephoto side-view photo
  (fuselage outline every few pixels, cockpit windows, 6 cabin windows, fin with dorsal fillet, tailplane at 56 % of the fin, engines)
  and published dimensions (span 15.66 m + winglets, 20 deg sweep, tailplane span 6.10 m). `gl/Hawker.kt`.
- Windows, cabin door (left), over-wing exit (right), navy + gold cheatlines, radome seam and nose light are painted by the jet shader
  from side-view shapes (crisp at any zoom). Navy winglets, fin cap and intakes as the owner liked.
- The web app loads the same mesh (`jet/flyntro-jet.bin/.json`, exported by the `HawkerExport` test).

## 1.5.0 (versionCode 6)
- Country names: one calm size for all (owner chose idea 2 of 5): shown only where the name fits inside its country, bigger countries first,
  dropped on collision, never under the chips, the dock or the screen edge (`gl/Labels.kt`, `gl/LabelSprites.kt`; the renderer gets the dock
  state and the navigation bar inset from MainActivity). Same rules as the web app.

## 1.6.0 (versionCode 7)
- Camera drag around the jet: the up/down range is now limited to what is possible (above the ground, below straight over the top) and the
  target is pulled back into that range, so there is no "dead" part of the swipe (before, the target kept going past the ground and you had to
  swipe back through nothing). Slightly gentler sensitivity. Same fix on the web (`applyUserView`). Test: `CameraDrag` in WorldTest.

## 1.7.0 (versionCode 8)
- Who you fly to is a surprise until the chat opens (owner): no name tag, no yellow dot at the destination, no name in the toast or the status text
  ("Flying to <city> · N mi"). When the jet touches down the city name fades in above it (`LandingDraw` in `gl/Labels.kt`, `landingTex` in
  `gl/LabelSprites.kt`) and goes when the chat opens. Same on the web (`targetLabel`, `#landLabel`).

## 1.8.0 (versionCode 9)
- While the jet flies the camera is fully automatic (owner): finger drag / pinch / double-tap do nothing, and the camera hint toast is gone
  (`World.viewOn()` is false; the old user-view code stays but is unused). Explore mode (spin the globe) still works when parked.
- Automatic zoom redone: close on the ground (jet ~95 px wide), eases out as the jet climbs (long flights go farther, short hops stay closer), back in
  for the descent and the landing roll. The jet is never smaller than ~40 px; zoom speed is limited to 0.3 /s so it never jumps. Test: `AutoZoom`.

## 1.9.0 (versionCode 10)
- The city you fly to is a surprise on the map too (owner): its normal map label is hidden (`World.hideDest`, set in `flyTo`, cleared when the chat
  is closed or the person is reported), the status text no longer names it ("Flying · N mi to go"), and only the big "CITY / COUNTRY" label above
  the jet at touchdown shows it. After the chat is closed the city name shows on the map where the jet is parked; a small town that is not in the
  city list gets a temporary entry (`syncDest` in `gl/Labels.kt`; web `setDest` / `destAllowed`). Test: `Surprise`.
- Camera much farther (owner: "ekstrem afer"): zoom factor 0.75 on the ground up to 1.3-2.4 in the air (a whole country in view); the jet model grows
  up to 2x with the zoom so it stays ~30 px wide (`js` in `World.step`, web `plane.scale`).

## 1.10.0 (versionCode 11)
- While the jet flies the person can ZOOM (two-finger pinch; wheel on the web; double-tap resets) but never rotate: one finger does nothing.
  Zoom range 0.35 (close) to 2.5 (far) times the automatic distance, remembered (`save.view.zoom`). A hint "Pinch to zoom in or out" shows at the bottom
  for 10 s after take-off (hidden when the person pinches or the jet lands). Web `viewOn()` / `showPinchHint`; Android `World.viewOn`, `viewZoom`, `PinchHint`.

## 1.11.0 (versionCode 12)
- No dots or rings for people on the globe any more (owner): neither real people nor the demo ones (TEST). `World.visibleNow` is false; the list of people
  online is no longer loaded (saves up to 40 Firestore reads per open). privacy.html no longer says "your city appears as a dot on the globe"
  (both legal pages and LEGAL_VERSION set to 2026-12-03). The profile city is still stored; it is shown only through FLY / the chat.
- The two chips at the top (country / status) are hidden while the jet flies (owner): `body.flying .status` on the web, `AppModel.inFlight` on Android.

## 1.12.0 (versionCode 13)
- **FLY v2** (`Fly.kt`, identical protocol to the web): no live listener on the whole queue any more; the queue is read in small pages from the server
  (12 per page, up to 6 pages, only people active in the last 130 s, longest waiting first). The ask / answer handshake lives in the shared chat document
  (`chats/{a_b}.fly`: aid, from, to, sid, xs, st ask|ok|no|x, at, u, p = asker's card, q = answer's card) and every step is a transaction, so a pair is always
  mutual. New session id per search; the search pauses in the background (queue doc removed) and resumes on return; changing the gender choice or the filters
  restarts it. "Still looking…" after 45 s.
- **Chat inside the chat document** (`ChatDoc`, same as the web): new chats keep the newest 100 messages of each person in `r.<uid>` → 1 write per message and
  no extra reads to open a chat. Old chats (or an old app version writing into `messages`) use the subcollection (newest 40 + "Load earlier messages").
- Presence every 20 min while visible; "Online" also from `seen.<uid>` and their last message; seen receipts debounced 2.5 s, flushed on close / background.
- Chats list: ordered query (`members` array-contains + `updatedAt` desc, limit 50; index in `firestore.indexes.json`, deployed), unordered fallback while
  the index is missing, listener retries with backoff. Profiles of chat partners: cache → card in the chat doc → server (at most every 10 min).
- **Drawing on demand** (`GlobeView`): `RENDERMODE_WHEN_DIRTY` + a Choreographer ticker: every frame while something moves (`renderer.busy`: camera, jet,
  contrail or labels changed in the last 8 frames, a touch, or any `AppModel.w {}` change), about 1 frame per second when still (the sun), nothing while
  the chat covers the globe. Uniform locations cached, no allocations per frame for the contrail, at most 6 new label textures per frame (LRU caches),
  country shapes parsed off the main thread, EGL config fallback (any color depth, depth 24/16) for simpler phones.
- Stability: `realtimeInit` retries with backoff (5 s → 2 min, one toast), clock sync every hour only while visible, chat listeners stop when a new flight starts.
- Tests: `WorldTest.okForMatchesWeb` + `chatDocMatchesWeb`; `FlyEmulatorTest` (Robolectric + Firebase emulators + the web code through `tests/webpeer.mjs`:
  Android asks the web, the web asks Android, both at once, pause / resume / stop). See `tests/README.md`. 23/23 pass.

## 1.12.1 (versionCode 14)
- The landing name (city + country, big letters above the jet) keeps its place: map names (countries, cities) that touch it fade away, and its black shadow is stronger
  (owner: "JAPAN" overlapped "TOKYO"). Web `landBox` in `targetLabel` / `updateLabels`; Android `Labels.update` + `LabelSprites.landingTex`.

## 1.12.2 (versionCode 15)
- Read ticks (✓ sent, ✓✓ seen) are no longer on every message: shown once, under the last message I sent (owner). Web `tkLine` / `refreshTicks`; Android `ChatSheet` (`__ticks` item).

## 1.12.3 (versionCode 16)
- Pinch zoom while flying now goes out as far as 8x the automatic distance (was 2.5x, which felt like "zoom in only"); the zoom is still remembered on the device only
  (`allowBackup=false`, so a reinstall starts with the normal camera). Web `ZOOM_MAX`, Android `World.ZOOM_MAX`.
- The parked jet no longer hides its city name: the name of the city you are standing in sits 20 px above the jet.

## 1.12.4 (versionCode 17)
- Parked jet vs. city name (owner): the city dot and name stay exactly on the city (the 1.12.3 shift of the label is removed); instead the parked jet slides about
  50 px to the screen-left (west) of the city once the chat is closed, so it never covers the name (`World.parkA`; web `parkA` in `step`). Camera and flight are unchanged.

## 1.12.5 (versionCode 18)
- Bug from the on-demand drawing (1.12.0): while the chat covered the globe nothing was drawn AND the world was not stepped, so the landing roll stood still and the jet only
  "landed" after the chat was closed (the map jumped and the jet was out of view until zooming out). `GlobeView` now steps the world about 15 times a second while covered (no drawing).
- No city name + dot under the parked jet any more (owner): `Labels` hides the target city label while `mode == "landed"` (web `destAllowed`); the jet stays exactly on the city
  (the sideways shift of 1.12.4 is removed).
- The place chip at the top ("São Paulo, Brazil") is bigger: 19 sp / 22 dp icon (web `#country.chip`).

## 1.12.6 (versionCode 19)
- Real cause of "I lose the jet after closing the chat" (owner): the first touch on the globe while parked started explore mode from the CAMERA's position (a few hundred
  miles south of the jet, looking straight down), so the jet was off screen (-47 % in the test) until the person zoomed out. `startExplore` now starts right above the jet
  when `mode == "landed"` (web `startExplore`). Test: `AfterLandingTouch`.

## 1.12.7 (versionCode 20)
- Moving the map after a landing (owner): the view no longer jumps. Parked after a flight, explore mode keeps the chase camera exactly as it is (`rig`: camera, target and up are
  turned around the globe's centre by the drag; the pinch scales the distance from the jet). Before, it jumped to a camera looking straight down at the globe's centre (1.12.6 put it
  above the jet, still a jump). Before the first flight (idle) the old orbit view is unchanged. Web `S.rig` / `rig`. Test: `AfterLandingTouch`.

## 1.13.0 (versionCode 21)
- The "Landed in X · Chat is open" chip is gone; in its place the chip shows the LOCAL TIME of the city you landed in ("Local time · Thu 3:42 PM"), exact with summer / winter time:
  zone from Open-Meteo (`Tz.zoneOf`, rounded city coordinates, cached in SharedPreferences `flyntro_tz`), time from the synced clock (`Clock.now()`) with `java.time` (web: `Intl`). Test: `LocalTimeTest`.
- New Settings panel (Account → Settings): clock 12-hour / 24-hour (`clock24`). More settings later (owner). privacy.html lists the Open-Meteo forecast call.

## 1.13.1 (versionCode 22)
- New app icon (owner chose #16): the word "flyntro" (Manrope ExtraBold outlines) in a cyan→blue gradient on a dark navy background. Android adaptive icon (`ic_launcher_foreground/background.xml`), web icons in `icons/` (favicon = the letter f).

## 1.13.2 (versionCode 23)
- In-app logo (login/loading screen and the chip at the top left) is now only the word "flyntro" in the cyan→blue gradient, no ticket (`Ticket()` in Widgets.kt draws the Manrope outline path). Web: `.wm` + `#wmP`.

## 1.13.3 (versionCode 24)
- Top-left logo has no pill background any more: the word has a thin dark outline + soft shadow so it stays readable on bright land or sea (web `.wm-s svg`, Android `Ticket(small)`).
- System splash (Android 12+): only the word mark on the dark background, no icon container (`values-v31/themes.xml`, `drawable/splash_logo.xml`).

## 1.13.4 (versionCode 25)
- Top-left logo: gradient word with only a soft dark shadow around it (no outline), owner's choice.

## 1.13.5 (versionCode 26)
- The app now uses https://flyntro.com/ (update check, APK download, clock sync) instead of flyntro.github.io. Older apps (≤1.13.4) still check the old address, which redirects to flyntro.com; they only follow it once GitHub Pages "Enforce HTTPS" is on (https→http redirects are not followed).

## Google Play bundle (.aab)
- `cd android && ./gradlew bundlePlay` → `app/build/outputs/bundle/play/app-play.aab` (same code, versionCode and signing key as the APK).
- Build type `play` = release, but `BuildConfig.SELF_UPDATE = false` (no in-app APK updater: Play policy) and `src/play/AndroidManifest.xml` removes `REQUEST_INSTALL_PACKAGES`. The downloadable APK (`assembleRelease`) is unchanged.
- Upload to Play Console; keep versionCode in step with the APK (raise it for every upload).

## 1.13.6 (versionCode 27)
- Launcher icon: the word is smaller (45dp wide instead of 64dp) so it looks like the web app icon.

## 1.13.7 (versionCode 28)
- Login button: the blue glow is drawn by hand instead of the system shadow (the button looked black inside after typing the password on some phones).
- Google Play build (`bundlePlay`): no update code at all any more: no "Check for updates" button, no update dialog, no `UpdateReceiver`, `startUpdate`/`Updater` are removed by R8 (`BuildConfig.SELF_UPDATE = false`).

## Releasing to Google Play (automatic)
Workflow `.github/workflows/play-release.yml` builds the signed bundle (`bundlePlay`) and uploads it to Google Play with the notes in `play-store/whatsnew/whatsnew-en-US`.
- **Release:** write the notes (US English, max 500 characters, no dating words), push to `main`, then `git tag v1.13.8 && git push origin v1.13.8`. A tag goes to the **internal** track as `completed`. versionName = tag without `v`; versionCode = 1000 + the GitHub run number (always grows, passed as `-PversionCode/-PversionName`, nothing committed).
- **Other track / draft:** GitHub -> Actions -> "Google Play release" -> Run workflow: `track` (internal | alpha | beta | production), `status` (draft | completed). Alpha = closed test. **Since 2026-12-30 nothing is sent by a push or a tag, only by hand when the owner says so; the rules are in CLAUDE.md, "Releasing to Google Play".**
- **Secrets** (GitHub -> Settings -> Secrets and variables -> Actions): `PLAY_SERVICE_ACCOUNT_JSON` (Google Cloud service account key, invited in Play Console -> Users and permissions), `KEYSTORE_BASE64` (`base64 -w0 android/flyntro-release.jks`), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (from the owner's local `android/keystore.properties`). The run fails if the bundle is not signed with certificate SHA-256 `d8c33b9b...872dcef`.
- **Rotate:** create a new key for the service account in Google Cloud (IAM -> Service accounts -> Keys), `gh secret set PLAY_SERVICE_ACCOUNT_JSON < key.json`, delete the old key and the local file. Never commit keys.
- The APK flow (`assembleRelease`, `download/flyntro.apk`, `download/android-version.json`) is separate and unchanged.

- 1.13.8 (2026-12-04): no app change. Google Play workflow uploads every Android change on main straight to closed testing (alpha), retrying as a draft while the app has not passed its first review. The "native debug symbols" Play warning stays: the only native libs (androidx graphics-path from Compose, datastore from Firebase) ship already stripped, so no symbols exist.
- 1.13.9 (2026-12-04): LOG IN / FLY button painted in one layer (glow + gradient face in a single drawBehind, no clip/alpha layers), so it never turns dark while typing; glow even on all sides. Robolectric screenshot test `BtnShot` (writes app/build/btn.png).
- 1.14.0 (2026-12-04, owner): Chats button moved from the top bar into the dock, a narrow square next to a wider FLY (unread badge on it); TEST is a small dashed chip just above the dock on the right (temporary, will be removed later). Web the same (`.chatb`, `.testb`).
- 1.14.1 (2026-12-05, owner): Chats list is full screen and opaque with a back button (arrow) at the top right; Settings moved out of the Account panel to a gear button in the top bar next to the profile button; Android Account panel no longer has Full screen (web keeps it). Web the same (`#chats`, `#btnSettings`).
- 1.15.0 (2026-12-05, owner): against fake accounts. (1) Email accounts must confirm their email: a verification email is sent at sign-up, `MailGate` locks the app until the link is opened (checks every 6 s and on resume; resend, log out). (2) App Check with Play Integrity installed in release/play builds (`MainActivity`), not enforced until the owner turns it on in the console. (3) Throwaway email services blocked at sign-up (`data/Accounts.kt`, same list as web `TEMP_MAIL` and `firestore.rules`). (4) Fake GPS (mock location) is refused by the location gate (`Places.isMock`, LocError 3). Rules: users/queue/chats/messages writes need `email_verified` and a non-throwaway email (`realMail()`); tests verify emails in the Auth emulator; new `tests/fakes.mjs`.

- 1.15.1 (2026-12-05, owner): **APK distribution removed completely.** The app is only on Google Play. Deleted `download/flyntro.apk` + `download/android-version.json`, `Updater.kt` + `UpdateReceiver`, the update dialog, "Check for updates", `BuildConfig.SELF_UPDATE`, `REQUEST_INSTALL_PACKAGES` and `src/play/AndroidManifest.xml`. Build type `play` stays (used by the release workflow). Older notes above about the APK are history only.
- 1.16.0 (2026-12-05, owner): **One account per device.** `AppModel.claimDevice()` (after the mail gate) writes `devices/{a-SHA256(flyntro:ANDROID_ID)}` + `priv/{uid}` in one transaction; when another account owns the phone the `DevGate` screen locks the app ("ONE ACCOUNT PER DEVICE", log in with another account). Rules allow FLY (`queue` create) only for the owner of a non-banned device. Delete account removes `priv/{uid}`. `FlyEmulatorTest` claims a device first.
- 1.16.1 (2026-12-05, owner): **Approximate location only.** `ACCESS_FINE_LOCATION` removed (Play asked why precise location is needed; the app only needs the city). The permission dialog asks for approximate location, `Places.position` uses `PRIORITY_BALANCED_POWER_ACCURACY`. Web uses `enableHighAccuracy: false`. Privacy page updated.
- 1.17.0 (2026-12-05, owner): **Profile photos (up to 4, optional).** Stored on Cloudflare (Worker `flyntro-photos` + D1, https://photos.flyntro.com, source `photos-worker/`), never in Firestore; `users.pics` = 4 version numbers. Every request carries the Firebase ID token (only signed-in, email-confirmed users see photos). `data/Photos.kt` (shrink to 1080 px WebP/JPEG ≤380 KB, upload/delete), `PicImage` (Coil with Bearer header, cache key `pic/uid/slot/ver`), photo grid in ProfilePanel (system photo picker, no storage permission), Avatar shows the first photo, chat header photo/name opens `Gallery`. Delete account deletes the photos.
- 1.17.1 (2026-12-05, owner: "location is not found although it is allowed", "buttons show no press"): `Places.position` now tries a recent fix, fused BALANCED (12 s), fused LOW_POWER (8 s), Android `LocationManager` (last known + `getCurrentLocation` per provider) and finally a known position up to 12 h old (only the city is used); separate gate messages for location turned off (`TURN ON LOCATION`, opens Location settings), city name not found, and other errors (`TRY AGAIN`). Every `Modifier.tap` shows a white ripple inside its shape; FLY button darkens while pressed; `eatTouches` has no ripple. Web: `button:active` scale 0.96 + darker.
- 1.18.0 (2026-12-05, owner): **Chat photos, view once.** Camera button next to the chat input (locked with a padlock until 5 messages from each person; tap shows the count). Pick a photo (system picker), choose 3/5/10/15/30 s (`SnapSend`), it goes to the Worker (`PUT /v1/s/{to}?secs=`; the Worker reads the chat doc with the sender's token and refuses before 5 + 5), then a chat message `{i, t: "📷 Photo", a, s: id, d: secs}`. The receiver taps "Tap to view photo": `GET /v1/s/{id}` returns it once and deletes it on the server; `SnapViewer` shows it with a countdown and closes by itself. Opened ids are kept on the device (`flyntro_snaps`). **FLAG_SECURE** (no screenshots/recording) while a chat photo or the profile gallery is open. Unopened photos are deleted after 7 days (hourly cron). Web: same, plus hide on blur/visibility/PrintScreen and a name watermark (a web page cannot block screenshots).
- 1.18.1 (2026-12-05, owner): no padlock on the chat camera button (it is only dimmer until 5 + 5); **Profile and Settings are full, opaque pages** that fade in (`Panel(full = true)`; web `#profile`, `#settingsPanel`), not sheets from the bottom; **"View my profile as others see it"** at the top of the profile page (`previewMe()` / web `#pfView`, opens the gallery with the photos as they are in the form); a person icon in the chat header opens the other person's profile (`viewBtn`). The gallery is drawn above the profile page.
- 1.19.0 (2026-12-05, owner): Chats page has the back button on the left of the title. **Press and hold a chat** (`Modifier.tapHold`) → `ChatMenuModal`: **Delete chat** (chat doc `h.<uid>` = server time; messages older than that are hidden for me, the chat comes back when they write again) or **Unfriend** (`h.<me>`, `h.<other>` and `un = {by, at}`: gone for both, nobody can write until FLY pairs them again with a newer `fly` answer; both phones keep the other uid for 24 h in `Store.unfUids()`, which is sent in `s2.avoid`, so FLY can connect them again after a day). Unfriend is also in the gallery (profile view) of the open chat, no new header button. Helpers `ChatDoc.hidAt/flyAt/ended` (web `hidAt/flyAt/chatEnded/chatShown`). No rule change (chat updates allow any field). Test: `node tests/unfriend-e2e.cjs`.
- 1.19.1 (2026-12-05, owner): Unfriend only for people added with Add friend (`isFriendOf`, gallery uses `isFriend`); **Delete chat = leave**: `h.<me>` + `un` (if not already ended); the other person keeps the chat with "*Name* left the chat" (`chatLeft`, no input row) and the list preview says so; No / Yes confirmation (`ChatMenuModal`). Same as the web.
- 1.19.2 (2026-12-08, owner: "FLY says Your profile is still loading", "no green location dot", "Sign in with Google does not work"): **Google sign-in**: the SHA-1s of the Play app signing certificates were missing in Firebase (only the upload key was there), so Credential Manager refused the Play version; added (Android 8–16 `ac9ec9b5…`, Android 17+ hybrid `2b37b3d0…` + PQC `adc8053e…`, plus their SHA-256 for App Check) and `google-services.json` updated; the button now uses `GetSignInWithGoogleOption` with plain error texts. **Start**: the profile and chats load in parallel with the location (`realtimeInit` no longer waits for `locEarly`, only a new profile does); FLY tapped early waits by itself (`flyWhenReady`: "Searching…" + "Finding your location…"), never the dead-end toast. `Places.position` asks for a **fresh** position each time (`CurrentLocationRequest`, balanced, `maxUpdateAge 0`) with time limits everywhere (lastLocation 4 s, Android location service ≤ 10 s in total, whole ≤ 35 s, city lookup ≤ 30 s, `Net.get` ≤ 12 s); the loading screen says "Finding your location…". `syncLocation` reuses a fix from the last 30 s. Delete account checks the 5-minute sign-in window first (nothing is removed when Firebase would refuse). Same on the web.

- 1.19.3 (2026-12-08, owner): **GPS first, network location as fallback.** `ACCESS_FINE_LOCATION` is back (with coarse; approximate alone is still enough). `Places.position` asks GPS (`PRIORITY_HIGH_ACCURACY`, 10 s) first when precise is allowed, then the network chain as before. People who allowed only approximate are asked once (`MainActivity.askPreciseOnce`). The exact position never leaves the phone: `Places.blur` snaps it to a 0.02° grid (~2 km) before the BigDataCloud lookup. Web: `enableHighAccuracy: true` first (10 s), then low accuracy. Privacy + Terms dated 2026-12-08, `LEGAL_VERSION` 2026-12-08. Chats page redesigned (owner chose idea 1 "Clean messenger"): search, chips All / Unread / Friends / Online, flag on the avatar, online dot, time, ✓/✓✓, unread count; picture test `ChatsShot`.
- 1.20.0 (2026-12-08, owner): **New Settings page (idea 5 "Glass")** with the profile card on top, quick switches and every setting: account (change password, log out), meeting people, privacy (online status, read receipts, blocked people + unblock), alerts + vibrate, display (clock, mi/km, city names, full screen), help and info, delete account. Includes the Chats redesign and GPS-first location of 1.19.3. Picture test `SettingsShot`.
- 1.20.3 (2026-12-08, owner): chat menu = sheet from below (idea 1: handle, person on top, options: View profile, Pin, Mark read/unread, Mute alerts, Add friend, Report and block, Delete chat, Unfriend); drag down to close the chat, the chat menu and the locked-photos sheet; locked chat photos = sheet with dots (idea 5) instead of a toast; toasts drawn above the chat; Settings labels "Interested in" / "Online status"; hint "Tap FLY to meet someone new".
- 1.20.4 (2026-12-08, owner): new login page (idea 5): the Earth at night with country borders turning slowly behind thin-line fields, starting over the country of the internet connection (Cloudflare trace, Europe without internet); "18+ only" removed from the footer; picture test `LoginShot`.
- 1.20.5 (2026-12-08, owner): new bottom bar: Chats left, round FLY raised in the middle (two rings; tapped: rings fade, STOP, waves run out while searching), Filters right (slides a panel up with Interested in + Age and countries); picture test `DockShot`.
- 1.20.6 (2026-12-09, owner): round FLY button smaller (64 dp instead of 88), smaller FLY / STOP letters and rings.
- 1.20.7 (2026-12-09, owner chose idea 2 "One capsule"): the bottom bar is one glass capsule: Chats icon | FLY pill (STOP + pill-shaped waves while searching) | Filters icon; no round raised button, no rings. `DockBar`, `FlyPill` replace `RoundFly`.
- 1.20.8 (2026-12-09, owner): no waves around FLY; while searching the pill's colors flow instead. The Filters panel is attached to the capsule and grows up out of it. The Chats page opens as a circle growing out of the Chats button.
- 1.20.9 (2026-12-09, owner chose idea 1 of 10): while searching the FLY pill says SEARCHING + small "tap to stop" and breathes (brighter / darker + soft glow) instead of flowing colors.
- 1.20.10 (2026-12-09, owner screenshot): dragging the Filters panel down no longer shows a box below the capsule: it sinks into the capsule (`swipeDownSink`); the capsule is opaque while the panel is open.
- 1.20.11 (2026-12-09, owner chose idea 20): the place at the top is a big calm sign (GJILAN, KOSOVO small under it), no box; no hint / "searching" line under it; country names never under it (`PlaceSign`, `chipsBottomDp`).
- 1.20.12 (2026-12-09, owner chose shadow idea 9): the city sign sits in one glass box with a thin cyan-blue edge and a soft glow (no separate shadows per line).
- 1.20.13 (2026-12-09, owner chose chat idea 7 "Their local time"): chat has no handle (close only with X, top left), Add friend + Report are round icon buttons in the header, avatar/name open the profile, no bio and no "Fly to someone new"; a cyan strip under the header shows city · their local time · distance (`LocalStrip`); round gradient send button.
- 1.20.14 (2026-12-09, owner chose bubble idea 10 "Frosted glass"): see-through glass bubbles (mine with a cyan edge), 14 sp text, the message area has a soft blue globe glow from the bottom.
- 1.20.15 (2026-12-09, owner chose typing idea 2): "is typing" is their small photo + three jumping dots in a glass bubble at the end of the chat (`TypingRow`), no text line under the chat.
- 1.20.16 (2026-12-09, owner): the status line under the city sign ("Still looking…", local time, …) is gone; only the sign stays.
- 1.20.17 (2026-12-09, owner chose idea 2 of 50): the place at the top is a small glass pill with a cyan pin and "City, Country" (`PlaceSign`).
- 1.20.18 (2026-12-09, owner): the chat X is a back arrow that always returns to the Chats page (also the system back); a chat opened from the list slides in from the right while the list moves left and darkens, back reverses it.
- 1.20.19 (2026-12-09, owner): Add friend = person + plus (person + check when friends, tap = "Unfriend?"); chat photos unlock in every chat (counted from the r lists like the Worker, not only `rs` chats); no person button on the main screen; Settings card = my profile as others see it, pencil = edit.
- 1.20.22 (2026-12-10, owner): no lines at the top of the profile page (only the "1 of 4" pill).
- 1.20.23 (2026-12-10, owner): new logo and app icon "Crescent Earth" (launcher, themed icon, splash, in-app logo), same as the web.
- 1.20.24 (2026-12-11, audit of both apps): **no crash at start on Android 8.0/8.1** (`layoutInDisplayCutoutMode` is set only on Android 9+, the theme item has `tools:targetApi="27"`); FLAG_SECURE for photos uses `LocalActivity` (a wrapped context gave null); camera photos on Android 8.x are turned by their EXIF orientation; the city lookup is cached per ~2 km cell (`Places` pref `geo_cell`, removed on Delete account) and retried once after 429/5xx (`Net.HttpError`); the globe stops drawing under every full page (`AppModel.coversGlobe()`: chat, Chats, Settings, Profile, gallery, Admin) and draws at once when it closes; `dispose()` runs once and drops pending main-thread callbacks; unused color removed. Lint: 0 errors (was 4). Unit tests pass. Play vitals (Reporting API works now): no crashes or ANRs reported.
- 1.20.25 (2026-12-11, owner): **notifications while the app is closed** (`data/Push.kt`: `PushService` = FirebaseMessagingService, data-only messages from the photos Worker; channel "messages"; one notification per chat, tag `c-<uid>`, replaced by the newer one; nothing while the app is on screen (`Push.foreground`), for muted or blocked chats, or when turned off; tap = `MainActivity` extra `flyntro_chat` → `AppModel.openFromPush` opens the chat over the Chats page). Settings → Notifications: **Notifications** (on by default, "Even when Flyntro is closed"; Android 13+ asks for `POST_NOTIFICATIONS` once on the first FLY / Send, or when turned on; blocked → opens the phone's notification settings), **Show message text** (off by default; turning it on opens `PvSheet`: works only when the other person turned it on too), In-app alerts, Vibrate. After a sent message `Photos.notify(to, id)`; `Push.sync` registers the FCM token + `pv` once a day (pref `pushreg`); log out removes the token (`Push.off`, `deleteToken`). Needs the Worker secret `FCM_SA` (Firebase service account key) to deliver to Android.
- 1.20.21 (2026-12-10, owner chose idea 8 "Big name"): the profile as others see it: photo fills the page, big name on top, city / local time / distance on thin lines, Add friend + Report in an open chat, "1 of 4" pill; tap = the photo grows to full screen (swipe, "2 of 4", dots) (`Gallery`).
- 1.20.20 (2026-12-10, owner): **Admin page** for the owner's account only (Settings → Administrator; `Admin.kt`, `ui/AdminUi.kt`): reports (open/handled), people search, warned/closed lists, history; per person: warn (presets or own text), pause 24 h / 7 d / 30 d, close (+ device ban + hidden photos), reopen, hide/show/delete photos, clear bio, remove from search, delete profile, copy uid, open Firebase console. Users: `WarnSheet` once per warning, `BanGate` while paused/closed (`mod/{uid}` listener). Picture test `AdminShot`.
- 1.20.2 (2026-12-08, owner): the account button (top right) opens **my profile as others see it** (the Account panel and the "View my profile" button on the profile page are gone; everything is in Settings). Settings: the profile card frame is an animated **LED light** running around it (`LedFrame`), no quick pills (duplicates), "Read receipts" without (✓✓), "Made with (heart) in Kosovo" + smaller version line at the bottom (`MadeIn`).
- 1.20.1 (2026-12-08, tester feedback): a new profile pre-fills **only the first name** from the sign-in name (Google gives the full name, which other people would see). Web: profile form + email login name.
- 1.20.32 (2026-12-12, owner): **Edit profile = idea 5 "Settings-style list"** (`ui/ProfileEdit.kt`, replaces the old form in Panels.kt): header back + "Edit profile" + Save pill; top card (avatar, name + tick, city + flag, Preview = gallery of the draft, "Profile N % complete" from 8 steps); photos card ("Photos · N of 4", MAIN, X, **press and hold to move** = `AppModel.movePic` → `Photos.order` → Worker `POST /v1/p/order`; rule "Only photos of you", no "optional"); Basics (name, age typed in the row, Woman/Man, City locked, From = country sheet, Work or study); About you (bio + counter, Languages ≤ 5 with search, Interests ≤ 6, Here to ≤ 3 chips, Next place = country, Talk about ≤ 80); Trust (Verified profile → verification); first profile keeps the 18+ / Terms boxes + CREATE MY PROFILE; back with unsaved changes asks (`LeaveSheet`). New fields in `data/About.kt` (`About.Me`, `Person.about`, same keys as the web), shown in the `Gallery` (FROM, WORK, SPEAKS, HERE TO, WANTS TO SEE, INTERESTS, LOVES TO TALK ABOUT; the bottom part scrolls, max 46 %). Same photos in a new order keep the blue tick (`tickPatch` compares sorted). Picture test `ProfileShot`.
- 1.20.33 (2026-12-12, owner): login page: the dark shade behind the form now follows the fields when the keyboard pushes them up (before it vanished once the form was above the start of the Earth; `LoginEarth` y0 = formTop − 70 dp). The web got the same fix and the same shade as Android.
- 1.20.34 (2026-12-12, owner): login: while typing, the LOG IN / CREATE ACCOUNT button is scrolled up to sit just above the keyboard (`AuthBox` `BringIntoViewRequester` on the button, `LineField(onFocus)`); Edit profile pick lists (Languages, From, Next place): every box sits at the same place on the right (name + native name share one weighted Row). "Next place I want to see" removed (row, step, gallery line; saving clears `next`); Work or study, About you, I'd love to talk about open `TextSheet` (own box above the keyboard; About you has several lines) from `TextRow`.
- 1.20.35 (2026-12-12, owner): profile as others see it: under the name AGE / LIVES IN with small labels (idea 6), no online status; the lines (HERE TO, SPEAKS, INTERESTS…) sit at the right edge like the web and long ones wrap (`GalLine`, `GalChips`); "I'd like to talk about" / LIKES TO TALK ABOUT (no "love").
- 1.20.36 (2026-12-12, owner): login: the page is no longer cut off above the keyboard (no dark strip); it scrolls so LOG IN sits just above the keyboard and Google goes under it (`StartOverlay` scrolls by itself, `AuthBox(onType, onBtn)`); profile label LOCATED IN; no position from the phone (location off, no fix, no city name) → the city from the internet connection (`Places.ipPlace`, BigDataCloud without coordinates; a blocked permission or a fake GPS still locks the app); the place sign says "Finding your location…" instead of Pristina, Kosovo until the city is known; launcher icon: the globe is smaller (scale 0.84, like the web icon).
- 1.20.37 (2026-12-12, owner): slogan "Meet people worldwide." on the login page; links to the website without .html (`SITE + "terms"`, `"privacy"`).
- 1.20.38 (2026-12-12, owner): no full screen mode any more (Settings row and `fs2` removed, bars always shown); login: the logo and slogan stay put while typing, only the form moves up over the keyboard; Admin page: App Check diagnostic line (real token or the error).
- 1.20.49 (2026-12-16, owner): a chat photo I opened on another device (op.<me> in the chat document) shows as Opened here too (`markSnap` from the chats listener; `snapSeenFor` so a mark before the profile loads never loses the saved list).
- 1.20.50 (2026-12-16, owner): no "→" arrows in texts people read (Google sign-in message, admin toast, store notes); paths are written as "Settings > Display". Also: the TEST button and all demo profiles are gone, no note under the chat input. **Languages**: Albanian, German, Spanish, French, Italian and Turkish next to English (`I18n.kt`: `T`/`TK`/`Th`/`Tb` read `assets/i18n/<lang>.json` made by `node i18n/build.mjs` from `i18n/strings.jsonl`; follows the phone language, English when Flyntro does not have it; Settings > Display > Language = `LangSheet`, pref `lang`; dates and numbers with the chosen `Locale` (`I18n.day`, `I18n.num`), capitals with `I18n.upName`; `CollapsePage` shrinks a long title to fit next to Save; FLY pill words on one line (`PillText`); `I18n.keepHy` keeps "E-MAIL" together in the email gate; photo Worker errors translated (`Photos.serverMsg`); picture test `LangShot`).
- **Version numbers start again at 1.0.0 (owner, 2026-12-22, first production release on Google Play)**: from now on
  new features raise the middle number (1.1.0), fixes only the last one (1.0.1), the first one only when the owner says so.
  The one place to change it: `versionName` fallback in `app/build.gradle.kts`; `./bump-version.sh` copies it to the web
  (`window.APP_RELEASE`, shown in Settings). versionCode keeps growing by itself (1000 + workflow run number), so Play and
  the in-app update are not affected by the reset.
- 1.1.1 (2026-12-31, sent to Google Play production, versionCode 1084; owner: "check everything 100 %, line by line, then send it to Google Play"; the whole list is in `SECURITY-AUDIT.md`, third check):
  - **Blocked = the chat is left too** (`leaveBlocked`, from Report and block and for every chat with a blocked person that comes in); no "delivered" to blocked people (`Push.delivered`).
  - **Settings on two devices are put together** (`data/PrefsCopy.kt`: `merge`, saved in one transaction by `prefsPush`; the last common copy is kept in the pref `flyntro_pbase_<uid>`), test `PrefsTest`.
  - **"Online status" off** deletes `lastSeen` from the profile, saving the profile writes none; `Person.hid` = a profile without it: never "Online" (`fromProfile`).
  - **The update window of Google Play waits** while something is open (`AppModel.inUse`, `Updates`); every picture from the server is opened at most 2048 px (`Photos.decode`).
  - Admin: Approve reads the photos again first; "Closed" does not count pauses that are over. Quoted chat photos are translated ("📷 Photo"). Delete account stops when the photos server refuses,
    says "no internet connection" only when that is the reason, and goes on saving the settings when the account stays.
  - Blocking a friend ends the friendship on both sides (`leaveChat(other, unf)`). Login page on small phones: with the keyboard open the logo fades away before the name field reaches it (`StartOverlay`, `headEnd`).
  - Checked with the real R8 app on an Android 8 emulator against the new rules: sign-up, email hour, profile, FLY with a web partner, chat, friend request, locked photos, report and block, blocked list,
    online status off, 24 languages sheet, log out, one account per device, log in, delete account (also "log in again first").
- 1.0.4 (2026-12-23, owner: accepted for production, "check both apps and send it"): **FLY looks again** when there is a reason (`Fly.lookAgain`: 25 s after an ask without an answer, at most 3 tries per person; after a page that could not be read; when my sign of life reached the server too late; `Session.no` = said no in this search; my queue document gone = join again), before, two people who fit but missed each other both waited for ever (test `FlyEmulatorTest.androidAsksAgain`); after Report and block in a chat opened from the Chats page the list is built again without that person.
- 1.0.5 (2026-12-30, went to Google Play as part of 1.1.0): Admin page shows three numbers (the Searching count is gone, it cost database reads); the Person page shows the email of the account (`Photos.adminMail`, needs the new photos Worker).
- 1.1.0 (2026-12-30, sent to Google Play production, versionCode 1083): every new profile photo must show exactly one clear face (`data/FaceCheck.kt`, on the phone, no new library); the dark shade of a profile is only behind the details at the bottom (`galShade`) and the details open with a tap (`GalHead`).
- 1.0.3 (2026-12-23, owner): the App Check token also goes along with photo downloads (`Photos.appCheck` with a 4 s limit, `warmCheck` for the image loader), so the photos server's database reads count as the real app. Same on the web.
- 1.0.2 (2026-12-23, owner: "check the Android app 100 %, bugs, security, performance; the same bugs in the web phone app"): every line of the app was read; the fixes, by area:
  - **Security**: ids, texts, numbers and places that the other person's app writes are checked before use (`ChatDoc.msgId/snapId/text`, `ChatDoc.validCard`,
    `AppModel.toPerson`): a made-up message id could close the app every time the chat was opened. Text typed for one chat and a photo picked in it can only go to that
    chat (`drafts`, `SnapDraft.p`). Log out and Delete account leave nothing of the account on the phone (`forgetAccount`, `MainActivity.restart(wipe)`: Firestore's
    copy, photos, settings, notifications, the push token); Delete account asks the photos server first (3 tries) and says when something could not be deleted
    (before, photos could stay). The search document no longer lists who I met lately (`joinQueue`: `s2` without `avoid`). No plain http (`usesCleartextTraffic=false`).
    Stricter `firestore.rules` for chats (see CLAUDE.md, needs the new rules live before this version).
  - **Bugs**: a connection that never answers (dead Wi-Fi) left the start at "Finding your location…" for ever, without TRY AGAIN (`Net.get`: no answer in time is an ordinary error
    now); when the city service does not answer, the city of the last time stays while the person is near it (about 25 km; before, the nearest city of the app's own list was
    taken, sometimes in another country, and written into the profile); a chat photo counts as opened only after the server answered (a weak connection lost it); the tap on a quoted message scrolls again; opening, closing and searching
    fast after each other no longer makes me invisible to others (`joinQueue`/`endSession`); pull to refresh can no longer leave the database offline; saving the profile and
    Settings without a connection says so instead of waiting for ever; settings are synced also when the start was offline (`prefsStart`); DevGate only locks a phone that really has
    another account; a phone language changed while the app runs is followed (`I18n.refresh`); emoji are never cut in half (`String.cut`); admin page: a slow answer about someone
    else never takes the place of the open person; the contrail ends at the jet's tail also on slow phones.
  - **Screens**: one shared bottom sheet (`Sheet` + `SwipeDown`: stays between the system bars, scrolls when it is higher than the screen, only its top part drags it closed),
    one shared window (`Modal`: Back closes it, above the keyboard), one shared lock page (`GatePage` + `GateTitle`: scrolls on small phones), labels of buttons on one line
    (`OneLine`), big titles with even letters (`Ui.title`), the whole row of a text field can be tapped (`typeTap`), the field you type in keeps room above the keyboard
    (`rememberRoom`), pages at most 520 dp wide on tablets (`pageSides`), logo and icons sharp on Android 8 (`Icons.sized`: paths are scaled as paths, never with a canvas scale),
    screen readers get names, roles and states (`named`, `picked`), texts people wrote keep their own direction (`own()`; the app itself is left to right).
  - **Performance**: the globe wakes the phone only while something moves (before, a callback every frame for ever), OpenGL draws outside the lock the touch needs, smaller label
    textures and caches, the 8 MB land file is read straight into place, chat documents are read off the main thread, long lists are lazy (`CollapseList`, countries, chats),
    animations (FLY pill, loader, LED light, keyboard, headers) are drawn without rebuilding the screen, profile photos show at once (`Photos.warmToken`), the Chats page opens
    with what the phone knows (`preloadProfiles`, `freshRows`), the app's code is compiled at install (`baseline-prof.txt`), the app is smaller (R8 without the blanket Firebase
    keep: 6.74 to 6.38 MB).
  - **Tests**: picture tests share `Frames.kt` (a whole run takes about 35 s), new `SheetProbe`, `ChecksTest`; build type `emu` (`src/emu`, never shipped) runs the R8 app on an Android
    emulator against the Firebase emulators through `tests/android-proxy.mjs` (checked on Android 8.0; see `tests/README.md`).
- 1.0.1 (2026-12-22, owner): the Language sheet (24 languages) ran under the status bar and its list did not scroll. Now it stops
  under the status bar, the list scrolls (opens at the chosen language) and only the top part drags it closed; the tick sits at the right
  edge. Pick sheets (languages, interests, country) keep DONE in view on small phones / with the keyboard. Same fix on the web. Test `LangSheetProbe`.
- 1.0.0 (2026-12-22, owner; built as 1.20.56 on the branch, renamed before release): Android 12+ copies nothing to the cloud
  backup or a new phone (`res/xml/data_extraction_rules.xml`); everything of 1.20.55 and 1.20.56 below.
- 1.20.56 (2026-12-17/18, owner): **17 more languages** (23 + English): Serbian Cyrillic + Latin, Russian, Polish, Greek, Finnish, Japanese, Chinese Simplified + Traditional, Portuguese of Brazil + Portugal, Spanish of Mexico (`es` = Spain), Indonesian, Dutch, Danish, Swedish, Norwegian Bokmål (`I18n.CODES`/`NAMES`/`of`, plural forms with ICU `PluralRules`, no space between CJK words in `T`, `colon()`); `CollapsePage` measures the title in one pass (`SubcomposeLayout`: a long title shrinks and never sits on Save), `MainLabel` + `fitWidth` (MAIN on one line), `distText` + translated units and clock, `PoseExamples` (the pose captions were English before), no split at a hyphen in es/pt/pl/sr (word joiner from `i18n/build.mjs`), picture test `LangShot` in all 23 languages. Not published yet (waiting for the owner, together with 1.20.55).
- 1.20.55 (2026-12-17, owner): **update from Google Play inside the app** (`data/Updates.kt`, Play In-App Updates `app-update-ktx` 2.1.0): when the app opens or comes back and Play has a newer version, Play's full-screen update window opens at once (IMMEDIATE; an update left half way is resumed; "Not now" waits 6 hours). Only for installs from Google Play.
- 1.20.54 (2026-12-17, owner: security check): `Person.photo` keeps only a Google account picture (`okPhoto` in data/Data.kt; any other address would have told that server who looked at the profile) and the app sends only such an address in its profile and FLY card; matches the stricter Firestore rules of the same day.
- 1.20.53 (2026-12-17, owner): Albanian "Dua të njoh": Vajza / Djem instead of Gra / Burra.
- 1.20.52 (2026-12-17, owner): **Admin panel in every language** (`Admin.kt`/`AdminUi.kt` through `T`; warning presets and refusal reasons still stored in English); Albanian texts reviewed ("Krijuar me ♥ në Kosovë"); `Photos.token()` takes a fresh token once the email is confirmed (no more "Confirm your email first" on SHOW MY POSE after confirming); **Text size setting removed** (always the normal size; `AppModel.small` and the `AppScreen` density gone).
- 1.20.51 (2026-12-17, owner): **our own account emails**: password reset and email confirmation are asked from the photos Worker (`Photos.mail`, `AppModel.accountMail`; `POST /v1/mail` with the app language), which sends a designed Flyntro email through Resend with a link to flyntro.com/auth; 429 = too many tries; any other failure = Firebase sends its plain email as before. `LEGAL_VERSION` 2026-12-17 (privacy: Resend).
  Same version: the TEST button, the demo profiles (`Demo` is now `Looks` with only the avatar colours), their pretend chats (`Store.chats`) and the typing dots are gone; old demo ids are dropped from `Store` and the synced settings; no note under the chat input (bottom padding 10 dp).
- 1.20.48 (2026-12-15, owner chose 4b + chevron): page headers = back chevron + title in the middle of the bar from the start (no big title); the bar turns solid as soon as the page moves and its colour also fills the status bar (`CollapsePage` draws above itself by the status bar inset); back icon = chevron everywhere (`Icons` "back").
- 1.20.47 (2026-12-15, owner: "everything the web has, also on Android"): **Text size Normal / Small** in Settings → Display (Small = everything over the globe 12 % smaller via `LocalDensity` in `AppScreen`; pref `small_web`, synced in `prefs/{uid}.s.set.small` like the web). Checked web vs Android: every other recent feature was already in both (web-only on purpose: full screen, status bar colour, Install row).
- 1.20.46 (2026-12-15, owner screenshot): pull-to-refresh Earth stays inside the pulled gap (`clipToBounds`, bottom aligned; before, `requiredSize` drew it half under the search box), test `PullShot`.
- 1.20.45 (2026-12-15, owner): **pull the Chats list down = refresh** (`ui/PullRefresh.kt`: `rememberPullRefresh` nested scroll in `CollapsePage(nested, belowTitle)`, `PullIndicator` = half Earth turning under a still jet, contrail from behind the Earth; `AppModel.refreshChats` = disable/enable network, waits for the live chats snapshot ≤ 8 s); **faster ticks** (delivered 0.4 s, seen 0.7 s, `seen` write carries `dl`).
- 1.20.44 (2026-12-15, owner): **chat opens at the newest message** (`toEnd()` ran before the list was measured; `FollowEnd` follows every layout change while `stick`, list state per chat, test `ChatEndProbe`); **page headers idea 4** (`ui/CollapsePage.kt`: back + Save in a small bar, big title scrolls away, then a solid bar with the title in the middle; Settings, Chats, Admin, Edit profile; test `HeaderShot`); Founder/Verified pill 28 dp like "1 of 4".
- 1.20.43 (2026-12-15, owner): **ticks** ✓ sent, ✓✓ grey delivered (`dl.<me>` written by the receiver's app from the chats listener and from `PushService` → `Push.delivered`; `dlTime`, `RealChat.dlOther`, `AppModel.dlOther`, `ChatRow.dl`), ✓✓ blue seen; **friend requests** (chat doc `fr`; `friendAsk`/`friendAnswer`/`frEvent`/`frPaint`, `FriendCard` with Decline / Accept, Unfriend writes `un`); chat header status Online / Active recently (orange, 24 h) / Offline without the dot on the photo (`onlineLevel`); round camera button; chat photos: "Opened" for both sides (`op.<uid>`, `snapOpenedWrite`), LED light around an unopened photo, no seconds for the receiver; FLY asks for notifications when they are off (`notifGate`, `NotifSheet`, 24 h snooze); new small notification icon (Earth top + jet).
- 1.20.42 (2026-12-15, owner): **reply**: swipe a message to the right (`SwipeReply`, past 60 dp, a reply icon fades in, tick vibration) → reply bar above the input ("Replying to <name>", X); the message keeps `q = {i, t (80), w}` in its `r` item (`Quote`, `AppModel.replyTo/replyOf/qName`); the bubble shows the quote (`QuoteBox`), a tap jumps to the message and lights it up (`jumpTo`, `flashId`). **The chat follows the newest message** unless you scrolled up (`stick` in `ChatSheet`; keyboard, typing dots and the reply bar keep you at the end; `forceEnd` for my own message). **Chats offline first**: the chats listener starts at once in `realtimeInit` (Firestore's copy on the phone), before the email/device/profile checks, so Chats and Friends show without a connection and update when online. Legal date 2026-12-15.
- 1.20.42 (2026-12-12, owner): DevGate names the account that owns the phone: the button says "LOG IN AS <NAME>" with their small round main photo (or first letter) at the right edge (`devOwner` reads `devices/{id}` + `users/{owner}` and the photo as a bitmap with the new account's token, before `dropNewAccount`; `DevOwnerButton`); a closed phone (`devices/{id}.banned`) or a paused one (`devices/{id}.pause` = pause end, written by the admin with Pause, removed by Reopen) shows a red line and a red button that names the problem instead of LOG IN: "ACCOUNT CLOSED" / "SUSPENDED · 3 DAYS LEFT" (`devLabel`, `devRed`), the round photo + name then sit under the button (`DevAv`); the email-hour sheet is closed when the gate opens.
- 1.20.41 (2026-12-12, owner): a brand-new account made on a phone that already has a Flyntro account is deleted at once (no profile, made in the last 30 min: `dropNewAccount` deletes prefs/grace and the sign-in account), DevGate says "The new account was not kept" (`devNew`).
- 1.20.40 (2026-12-12, owner): settings, filters, friends, blocked, pinned and muted chats are kept in the account (`prefs/{uid}`, `AppModel.prefsSnap/prefsApply/prefsPull/prefsPush`, same as the web) and come back after logging in on any device; a light tick on every button tap while Settings → Vibrate is on (`Haptic.tick` in `Modifier.tap`, the vibrator directly, `VIBRATE` permission), because the phone's own touch vibration is often off.
- 1.20.39 (2026-12-12, owner): Google button keeps its white face after the account picker is closed (drawn in drawBehind, no clip/alpha layer); the login form follows the keyboard frame by frame (no delay); tap vibration on buttons follows Settings → Vibrate (`applyHaptics`, `isHapticFeedbackEnabled`).
- 1.20.31 (2026-12-12, owner): **fix: Edit profile did not open** (the pencil in Settings, and the first profile of a new account): `ProfilePanel(m)` had been dropped from `Screens.kt` with the admin update of 2026-12-10; it is drawn again right after `SettingsPanel`.
- 1.20.30 (2026-12-11, owner): **blue tick icon everywhere** (`Ic("vcheck")` = `VTick`, no dark circle in `FlightSheet`); VERIFY TO FLY pill without an icon; **read receipts** use the Settings icons (`check` = sent, `ticks` = seen) in chat + chat rows; **new photos after the tick** → `users.vf = false` + `vr` = server time (`tickPatch`/`tickApplied`), Settings "In review: you changed your photos", `Verify.kt` review state, admin Verify tab status `re` (`AdmPics`, Approve gives the tick back); **reports**: the first report writes `flag/{uid}` → automatic warning (`Admin.watchFlag`, `WarnBody(flag)`), the admin list shows only people reported by 2 different people (or underage); **Report a problem or send feedback** in Settings → Help and info (`FeedbackSheet`, `AppModel.sendFeedback`, `feedback/{id}`), admin tab **Feedback** (delete with `delFeedback`); **founder gold tick** (`GTick`, `NameTick`, `isFounder` = `Admin.ADMIN_UID`) after the flag in the chat header, chat rows, Settings card, "Founder" pill in the gallery; a tap on any tick opens `TickSheet` ("Founder of Flyntro" / "Verified profile").
- 1.20.29 (2026-12-11, owner): after 10 flights without the blue tick the **FLY pill becomes "VERIFY TO FLY"** (`flyLocked`, `FlyPill(verify)`, `flyVerify` opens the verification) instead of a blocking sheet; the 5–9 reminder says "You have to verify your profile after 10 flights to keep finding people."
- 1.20.28 (2026-12-11, owner): **10 FLY flights without the blue tick** (`AppModel.flightsN/loadFlights/countFlight` on every FLY pairing, not TEST; `flyGate` + `FlightSheet` in Panels.kt: from the 5th flight a warning "N flights left … For safety, verification is required." with VERIFY MY PROFILE / "Not now, fly"; at 10 FLY stops until `users.vf`; rules `flights/{uid}` + `flightsLeft()` on `queue` create); **no "Give me another pose"** (the Worker returns the same pose while its 15 minutes run); the profile as others see it shows **✓ Verified** at the bottom left next to "1 of 4" instead of the tick after the name.
- 1.20.27 (2026-12-11, owner): blue tick poses are **real-looking example photos** (Canva AI, `assets/poses/mNN.webp` / `fNN.webp`, the man or the woman by profile gender; `PoseArt(i, g, size)` loads the asset), all 20 poses one-handed (#18 = finger on the lips instead of two thumbs up), checked at full size for AI hand mistakes; 4 random examples (`Poses.examples`, SecureRandom).
- 1.20.26 (2026-12-11, owner): **1 hour before the email must be confirmed** (`AppModel.requireVerified` → `graceStart` / `mailLock`; Firestore `grace/{uid}` {t = server time} made once; `GraceSheet`: why + time left, GOT IT unlocks after 10 s; checked every 30 s and on resume; after the hour `MailGate`). **Blue tick = verified profile** (`ui/Verify.kt` `VerifySheet`, `VTick`, `PoseArt`; `data/Poses.kt` 20 poses = web `POSES`; Settings → Account → Verified profile: ask for a random pose, front camera selfie (`MainActivity.takeSelfie`, FileProvider), 15 min, sent to the photos Worker `/v1/v`; admin tab Verify (`AdmVerify`: selfie + pose + all profile photos, Approve / Refuse with a reason, Remove blue tick); approving sets `users.vf` and deletes the selfie). Tick in chat header, chat rows, gallery, settings card. Fix: the "Show message text" sheet is drawn above Settings (it showed only after leaving Settings).
