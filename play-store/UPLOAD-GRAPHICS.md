# Task: upload the new Flyntro graphics to Google Play (via Chrome)

For a local Claude session that uses **Google Chrome** (Claude in Chrome). The owner is already signed in to Play Console in Chrome.
The owner speaks **Albanian**: write to them in Albanian, short and simple.

## What to do
Replace the store graphics of **Flyntro** (`com.flyntro.app`, developer "berisha.apps") with the new ones. The new logo is "Crescent Earth": the Earth at night, a jet, and FLYNTRO in white.
Change **only the graphics**. Do not change texts, prices, tracks, releases or other apps.

## 1. Get the files on this computer
The files are in the repo `flyntro/flyntrorepo`, branch `main`, folder `play-store/`:

| Play Console field | File | Size |
|---|---|---|
| App icon | `icon-512.png` | 512 × 512 |
| Feature graphic | `feature-graphic-1024x500.png` | 1024 × 500 |
| Phone screenshots (in this order) | `phone-1-login.png`, `phone-2-home.png`, `phone-3-searching.png`, `phone-4-flight.png`, `phone-5-chat.png`, `phone-6-profile.png`, `phone-7-filters.png`, `phone-8-settings.png` | 1080 × 1920 |

Ways to get them (use the first one that works):
- If the repo is cloned here: `git pull` on `main`, then use `<repo>/play-store/`.
- Or `git clone https://github.com/flyntro/flyntrorepo.git` (the owner's GitHub sign-in), then `flyntrorepo/play-store/`.
- Or the owner already downloaded `flyntro-play-graphics.zip` from the cloud session: unzip it (usually in `Downloads`).

Check that all 10 PNG files are there before you open Play Console. Note their full paths for the uploads.

## 2. Open the store listing
1. In Chrome open https://play.google.com/console and choose the app **Flyntro: Meet People Worldwide** (`com.flyntro.app`).
2. In the left menu go to **Grow users → Store presence → Store listings**, then open **Main store listing**. (Older menu: **Store presence → Main store listing**.)
3. Scroll to **Graphics**.

## 3. Replace the graphics
1. **App icon**: remove the old one (the word "flyntro" in blue), then upload `icon-512.png`.
2. **Feature graphic**: remove the old one, then upload `feature-graphic-1024x500.png`.
3. **Phone screenshots**: delete **all** old screenshots (they show the old "flyntro" logo), then upload the 8 new ones. Drag them into the order `phone-1` … `phone-8` if needed.
4. Leave the 7-inch and 10-inch tablet screenshots, the video and all texts as they are.

How to upload: use Chrome's file upload tool with the full local path of each file. If the browser tools cannot pick a local file, stop. Tell the owner in Albanian exactly which file goes in which field (e.g. "Kliko *Upload* te App icon dhe zgjidhe `icon-512.png`"), wait until they have done it, then continue.

## 4. Save and send for review
1. Press **Save** at the bottom of the page. Check that no field shows an error (red text).
2. If **Managed publishing** is on, go to **Publishing overview** and press **Send changes for review** for these listing changes only. If other changes (for example releases) are also waiting there, do **not** send. Ask the owner first.
3. Google reviews listing changes, usually within a few hours to a few days.

## 5. Report to the owner (in Albanian)
Short: what was changed, whether it was sent for review, and any error message word for word. Example:
"U ndërrua ikona, feature graphic dhe 8 screenshotet. U ruajt dhe u dërgua për shqyrtim te Google."

## Do not
- Do not touch other apps in the account.
- Do not change the app name, descriptions, category, contact details, prices or countries.
- Do not start, promote or roll out any release, and do not touch testing tracks.
- Do not change account settings, users or payments.
- Do not delete the app or the listing.
- If a dialog asks for something not described here (a policy declaration, a payment, a new account), stop and ask the owner.
