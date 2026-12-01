# Flyntro

**Meet someone anywhere in the world.** Spin a 3D globe, choose who you want to meet, tap **FLY**: a private jet flies to a random person, lands on their dot, and a chat opens.

Live site (GitHub Pages, served from `main`): https://flyntro.github.io/flyntrorepo/

> Profiles and chats are **demos, not real people** for now. See [Roadmap](#roadmap).

## Start here

| I want to… | Go to |
|---|---|
| Understand the project and its rules | [`CLAUDE.md`](CLAUDE.md) (architecture, decisions, status, checklist) |
| Run it | open `index.html` through a local server (see below) |
| Change the app | `index.html` (everything is in this one file) |
| Change the legal texts | `terms.html`, `privacy.html` (**always update together with the app**, see `CLAUDE.md`) |
| Publish | push to `main` (GitHub Pages deploys it in 1-2 minutes) |

## Files

```
index.html     the whole app: HTML + CSS + JavaScript (Three.js globe, flight, chat, accounts)
terms.html     Terms of Service
privacy.html   Privacy Policy
CLAUDE.md      project memory for Claude Code and for humans
README.md      this file
```

## Run locally

Accounts use the browser's crypto API, so use `http://localhost` (not `file://`):

```bash
python3 -m http.server 8000      # then open http://localhost:8000
```

An internet connection is needed: Three.js and the map data come from a CDN.

## How it works

1. **Account.** Log in or create an account. Creating one requires the **18+** box and the **Terms + Privacy** box. Once signed in, the globe opens by itself; everything you need (who to meet, age and countries, FLY) is in the bottom panel. The account button (top right) has Log out, Delete account and the legal links.
2. **Globe.** Drag to spin, pinch or wheel to zoom. Black land, blue oceans, sharp borders, non-overlapping country and city names.
3. **Day and night.** The sun position comes from the exact UTC time (fetched from a time service), so the lit side of the globe is real.
4. **Fly.** Pick Women / Men / Everyone and tap FLY. The jet takes off, cruises and lands on the person. The camera changes automatically (side view at takeoff and landing, pulled back in cruise, city overview at the end).
5. **Chat.** Opens full screen on phones. You can add a friend, report and block (one button), or fly to someone new.
6. **Data.** Chats, friends, blocked people and visited countries are saved on the device, per account.

## Accounts

* **Demo mode (now):** accounts live in `localStorage` on the device; passwords are stored as PBKDF2 hashes.
* **Real accounts (next):** paste your Firebase web config into `FIREBASE_CONFIG` near the top of the script in `index.html`. Sign-up, log-in, password reset and delete-account then use Firebase Authentication. Update `privacy.html` first (see `CLAUDE.md`).

## Roadmap

- [ ] Firebase project + real accounts (`FIREBASE_CONFIG`)
- [ ] Firestore for profiles and real-time chat (with security rules)
- [ ] Send reports to a server and review them
- [ ] Fill in the contact email in `terms.html` and `privacy.html` (`[YOUR CONTACT EMAIL]`)
- [ ] Package for Android (Capacitor or TWA) and publish on Google Play
- [ ] Play Store extras: data-safety form, content rating, privacy-policy URL

## License / credits

Map data and libraries are loaded from public CDNs (jsDelivr, unpkg); flags from flagcdn.com. Add a license here when you decide on one.
