# Flyntro native Android app – plan and progress

Goal (owner, 2026-12-02): a **100 % native Android app** (Kotlin) with **every feature of the web app**, nothing left out.
The globe is drawn with **OpenGL ES 3.0** (own renderer). UI in **Jetpack Compose**. Backend: the same Firebase project `flyntro`
(same Auth users, same Firestore data and rules), so web and Android users meet each other.
If a session stops (usage limit), a scheduled task resumes the work every 3 hours (scheduled task id `trig_01CayQrmveKgW3xtcCHu28Vm`, delete it when everything is done): read this file, do the next unchecked items, build, commit, push.

## Build environment (cloud container; /opt is not kept between sessions)
Run `android/setup-sdk.sh` (installs Android command-line tools, platform 35, build-tools 35 into /opt/android-sdk).
Build: `cd android && ./gradlew assembleRelease` (or `gradle` from /opt/gradle). Output: `android/app/build/outputs/apk/`.
The finished APK is copied to `download/flyntro.apk` (served by GitHub Pages: https://flyntro.github.io/flyntrorepo/download/flyntro.apk).

## Identity
- Package: `com.flyntro.app`, app name **Flyntro**.
- Signing: release keystore `flyntro-release.jks` is **not** in the repo (secret). The owner keeps a copy (sent in chat).
  If the container lost it, ask the owner to upload it again. Without the same key, a new APK cannot update an installed one.
- Firebase Android app registered in project `flyntro`; `android/app/google-services.json` is public config (OK to commit).

## Feature checklist (web app parity)
### Project and build
- [ ] Gradle project (Kotlin, Compose, Firebase BoM, Play Services Location, Credential Manager), adaptive icon (ticket logo), fonts (Space Grotesk, DM Sans, Manrope – OFL)
- [ ] Release signing, versionCode/versionName, APK builds in the container
### Start, accounts, legal
- [ ] Opaque loading screen with the ticket logo until the globe, borders, time sync and location are ready
- [ ] Log in / Create account (email + password, 18+ box and Terms + Privacy box required), Forgot password, Continue with Google
- [ ] Profile form (first name, age 18–99, woman/man, city from the device location – read only, about-you ≤160, 18+ and Terms on first save)
- [ ] Account panel: name/email, edit profile, log out, delete account (profile too), Terms / Privacy links
- [ ] Location required: lock screen until allowed; city from GPS (BigDataCloud reverse geocode + Open-Meteo city centre), re-sync on resume; exact position never stored
- [ ] Immersive full screen (no status / navigation bar)
### Globe (OpenGL ES)
- [ ] Sphere with land texture from world-atlas 50m (signed-distance coastline: black land, blue ocean, darker towards the poles)
- [ ] Country borders as lines, stars background
- [ ] Real day / night from exact UTC time (time.now → Cloudflare → Date header), sun far in space, sun glint on water, atmosphere rim, dusk glow
- [ ] Country names fitted inside each country (size by country, 2 lines for long names, capped ~France size, fixed to the middle, Russia measured across the 180° line), city names by zoom tier, no overlaps
- [ ] Explore: drag to spin, pinch to zoom (limits as web), opens on the person's own continent
- [ ] People markers (pink / blue dots with pulse ring), demo markers only for the target when signed in
### Flight
- [ ] Jet 3D model (same geometry as `buildJet`), JET_SCALE
- [ ] Taxi, take-off, cosine climb, cruise, cosine descent, flare, landing roll; long way round for same country / < 760 km
- [ ] Contrail ribbon glued to the jet, shrinks during the landing roll
- [ ] Camera: north always up, automatic zoom only; one finger orbit/tilt, pinch zoom around the jet, saved per account, double-tap reset
- [ ] Status chips (country under the jet / "Over the ocean", climbing / flying / descending with miles, landed), target label
### Meeting people
- [ ] Dock: Women / Men / Everyone, Age and countries (dual age slider, all 237 countries with flags and search, only / all except)
- [ ] FLY: live pairing through `queue/{uid}` (same algorithm: hash order per 15 s slot, both sides fit, avoid people met in the last hour, heartbeat 60 s, fresh < 130 s), "Searching… tap to stop"
- [ ] TEST: demo profiles (same list, replies, typing) – FLY never shows demos
- [ ] Online people on the globe (active in the last 15 min, max 40, one query + refresh after 10 min), presence every 6 min while visible
### Chat
- [ ] Full-screen chat: header (avatar, name, age, flag, city, online/offline), bio, Add friend, Fly to someone new
- [ ] Real-time messages (newest 40 + Load earlier), pending dimmed, failed send returns text, ticks ✓ / ✓✓ (seen), seen receipts
- [ ] Report and block (one button, reasons, blocked never met again, chat removed, report to Firestore)
- [ ] Chats list with unread dots, toast for new messages, demo chats kept on the device
### Finish
- [ ] Not-a-dating-app wording everywhere, US English
- [ ] privacy.html / terms.html mention the Android app (same data) – update LEGAL_VERSION
- [ ] Update check: app reads `download/android-version.json` and offers the new APK
- [ ] APK delivered to the owner + `download/flyntro.apk` on GitHub Pages
