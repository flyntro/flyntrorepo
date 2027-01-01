# Flyntro: "Location permissions" declaration in Play Console

> Shqip, për pronarin: këto janë hapat për sesionin lokal të Claude, që e plotëson deklaratën e lokacionit me shtesën e Chrome.
> Asgjë nuk dërgohet pa e pa ti më parë. Afati: 28 janar 2027.

Prepared 2026-12-22. App: **Flyntro** (`com.flyntro.app`). Owner's choice: **keep precise location and fill the declaration** (no app change).

## Facts (true for every version on Play, incl. 1.0.0 / versionCode 1078)

- Permissions in the manifest: `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`. **No `ACCESS_BACKGROUND_LOCATION`.**
- Location is read **only while the app is open and on screen** (at start and when it comes back to the foreground). Never in the background, no location service, no geofencing.
- Why: the app needs the person's **city** for its core feature, FLY: the globe starts at their place, the jet flies from their city to the person they are connected with, and the profile shows city and country. Distance and local time in a chat are counted from the city.
- On the device the exact position is **rounded to about 2 km** before anything is looked up. Only that rounded point is sent to the city lookup service (BigDataCloud), and only city, country and the city centre (2 decimals) are stored. The exact GPS position is never stored or shared.
- People who allow only approximate location can still use the app. If the phone gives no position at all, the city comes from the internet connection.
- Without any location permission the app cannot be used (a lock screen explains why), because FLY needs a city.
- Privacy policy: https://flyntro.com/privacy (section about location). Data safety form: "Approximate location" and (since 2027-01-01) "Precise location", collected, not shared, required, App functionality.

## Steps for the local Claude session

1. Open https://play.google.com/console, app **Flyntro**, then **Policy > App content** (or the warning on the Dashboard), then **Location permissions** ("Manage" / "Start declaration").
2. Read every question on the form. Answer only with the facts above. Short answers below; each box allows at most 300 characters.
3. **Stop and tell the owner without submitting** if the form:
   - says the app uses **background location** (it does not: then something on Play is wrong, report what Play shows and for which versionCode), or
   - asks for a **video**, or
   - asks something the facts above do not answer.
4. **Before pressing Save / Submit, show the owner the filled form and wait for their OK.**
5. After submitting: if Play asks to send the change for review (Publishing overview), send it only after the owner's OK. This is a separate review; it does not touch the production access application sent on 2026-12-22.
6. Tell the cloud session (through the owner) what was submitted and what Play answered.

## Answers (paste, shorten only if a box is smaller)

**Does your app access location in the background?**
No. Only while the app is open and in the foreground.

**Which location permissions does your app use and why? / Describe the feature that uses location**
> Flyntro uses location only while the app is open, to find the user's city. FLY, the main feature, starts on the user's city and flies a jet from there to the person they get connected with. The profile shows city and country. No background location.

**Why does the feature need precise location? (if asked)**
> Precise location finds the right city quickly and reliably, also near city borders. On the device the position is rounded to about 2 km before the city lookup, and only city, country and the city centre are stored. The exact position never leaves the phone.

**How do users know? / Prominent disclosure (if asked)**
> Android asks for permission when the app starts and a screen explains that the city is needed for FLY and the profile. Users can choose approximate location and the app still works. Our privacy policy explains it: https://flyntro.com/privacy

**Is location data shared with third parties? (if asked)**
> No. A rounded point (about 2 km) is sent to a city lookup service (BigDataCloud) only to get the city name. It is not sold or shared for ads. Only the city is kept.

## Update 2026-12-22: owner chose to submit the declaration (route 1, keep precise location)

What Play shows (reported by the local session): only `ACCESS_FINE_LOCATION` is declared, no background question,
a list of **User-facing features** and a **Precise location reason** box (up to 4000 characters) that also asks why the
Android 17 **location button** is not enough.

**User-facing features:** tick only **Other**. If it asks for a description:
> Finding the user's city for FLY (the main feature: the globe and the jet start from the user's city) and for the city shown on the profile.

**Precise location reason (paste as is):**
> Flyntro needs the user's city for its main feature, FLY: the globe and the jet start from the user's city, the jet flies from there to the person they get connected with, and the city and country are shown on the profile and used for the distance and local time in a chat. The city must be right, because other people see it.
>
> Why approximate location is not enough: on many phones approximate location is not available or arrives very late, for example when the network location provider or Wi-Fi scanning is turned off, indoors, or on phones without Google location services. In our testing this left people stuck on the location screen. With precise location the phone can also use GPS, so the city is found quickly and reliably. Near city and country borders approximate location can also give the wrong city or even the wrong country, which would then be shown to others.
>
> We keep the data minimal: precise location is used only while the app is open, never in the background. On the device the position is rounded to about 2 km before the city lookup, and only city, country and the city centre (2 decimals) are stored. The exact position never leaves the phone. Users who allow only approximate location can still use the app.
>
> Why the location button is not enough: the app needs the city automatically every time it opens and when it comes back to the foreground, before the user taps FLY, so FLY starts from the right place and the city on the profile stays current when the user travels (the profile city cannot be typed; it always comes from the location, which also prevents fake places). A button that shares location once per tap would make users tap it every time they open the app, and a forgotten tap would leave a wrong city on their public profile.

Then: **show the owner the filled form and wait for their OK before Save / Submit**, as in the steps above.
