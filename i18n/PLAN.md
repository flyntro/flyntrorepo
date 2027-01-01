# Translations: plan and progress (owner, 2026-12-16)

The owner asked (Albanian, 2026-12-16): add **Albanian (sq), Spanish (es), French (fr), German (de), Italian (it), Turkish (tr)**
to the web app and the Android app, word for word, every translation checked twice, no spelling mistakes.
A language picker in **Settings > Display** (web + Android). At start the app follows the phone's language;
if Flyntro does not have that language, it uses English. When everything is done: publish automatically
(`./bump-version.sh`, commit, push the branch and `main`), delete the scheduled task `trig_01QSHULEdysYGF1S3WgtQJrW`
(hourly check-in that resumes this work if a usage limit stopped the session), tell the owner in Albanian.

Not translated on purpose: Terms and Privacy pages (English stays the official text), 404.html (download.html and its 22 languages have their own texts in landing/texts since 2027-01-01),
user content (names, bios, messages, city names). The store listing stays English for now.

## How it works
- Keys are the **English text** itself. Placeholders: `{name}`, `{n}`, … (same names on web and Android).
- Master file: `i18n/strings.jsonl`, one line per key: `{"k": "English", "sq": "…", "de": "…", "es": "…", "fr": "…", "it": "…", "tr": "…"}`.
- `node i18n/build.mjs` writes `i18n/<lang>.json` (web fetches it) and `android/app/src/main/assets/i18n/<lang>.json` (Android reads them as assets)
  and checks: every key used in the code is in the master, every language has every key, placeholders match.
- Web: `T('text', {name})`, static HTML is translated once at start by `i18nDom()` (text nodes + placeholder/title/aria-label);
  language: `localStorage.flyntro_lang`, else `navigator.language`; `<html lang>`; dates with `Intl` in that language;
  country / language names with `Intl.DisplayNames`.
- Android: `T("text", "name" to x)` (object `I18n`, state-backed so Compose redraws on change); language: pref `lang`, else
  `Locale.getDefault()`; dates with that `Locale`; country / language names with `Locale.getDisplayCountry/Language`.
- Style: German "du", French "vous", Spanish "tú", Italian "tu", Turkish polite "siz", Albanian "ti"; no dating words
  (French: no "rencontres"); FLY stays FLY, Flyntro stays Flyntro.

## Checklist
- [x] 1. Web infra: T(), language detection, dictionary loading, i18nDom, Settings > Display > Language sheet, Intl locale, DisplayNames
- [x] 2. Web: wrap every user-visible string in T() (script) – go through the whole script top to bottom
- [x] 3. Android infra: I18n.kt, assets copy task, Settings > Display > Language, Locale for dates, display names
- [x] 4. Android: wrap every user-visible string in T()
- [x] 5. build.mjs (extract keys from both apps + static HTML, check)
- [x] 6. Translations: master strings.jsonl, all keys, 6 languages
- [x] 7. Review pass 1 (each language, every line)
- [x] 8. Review pass 2 (each language, every line)
- [x] 9. Look at the screens in German/French/Turkish/Albanian (long words, 420 px) on web + Android picture tests; fix overflow
- [x] 10. Tests (web e2e in English still pass; i18n check), docs (CLAUDE.md, PROGRESS.md, whatsnew), publish, delete the scheduled task

## Progress notes
(newest last)
- 2026-12-16: steps 1–5 done and committed on the branch only (part 1 = web `bc978ab`, part 2 = Android `e71e87f`).
  `node i18n/build.mjs --missing` lists 557 keys. Admin panel was English at first (translated on 2026-12-17, see CLAUDE.md),
  except what users see (ban gate, warnings, refusal reasons, presets via `TK`). Next: write `i18n/strings.jsonl`
  in batches (`i18n/parts/NN.jsonl`, joined by the build), review twice, build, check screens, tests, docs, publish.
- 2026-12-16: translations written (572 texts) and reviewed twice per language (commits up to `151bdde`). Screens checked
  in all 7 languages at 420 px (web) with a helper outside the repo; fixes: Albanian dates/country names on the web from
  CLDR data in the dictionaries (`dfmt`, `num`, `@c:`/`@l:`/`@mon`/`@wd`/`@ap`/`@sep`), long header titles shrink next to
  Save (web `fit()`, Android `CollapsePage`), French "Tous", Turkish capitals only for Turkish names (`upName`), photo
  Worker errors translated (`SERVER_MSGS`). Tests run in English, docs updated, published.

## Round 2 (owner, 2026-12-17): 17 more languages
Asked: Serbian, Russian, Japanese, Chinese (both: Simplified = China/Mandarin, Traditional = Taiwan/Hong Kong, where Cantonese
is spoken), Portuguese (Brazil + Portugal), Spanish of Mexico (+ make the old `es` Spain Spanish), Indonesian, Dutch, Danish,
Polish, Swedish, Norwegian (Bokmål), Finnish, Greek. "Slowly, no spelling or grammar mistakes, 100 %." Continue by itself
after a usage limit (scheduled task every 2 h into the session; disable it when done). **Keep everything on the branch**
(the Android in-app update commit `1bc840b` is on hold: "mos e qo niher prit"); ask the owner before publishing.

Codes: `sr` (Cyrillic; `sr-Latn` is made by the build from `sr`, letter by letter), `ru`, `ja`, `zh-Hans`, `zh-Hant`,
`pt-BR`, `pt-PT`, `es` (Spain), `es-MX` (all of Latin America), `id`, `nl`, `da`, `pl`, `sv`, `nb` (also `no`/`nn`), `fi`, `el`.
Phone language: zh-TW/HK/MO/Hant = zh-Hant, other zh = zh-Hans; pt-BR = pt-BR, other pt = pt-PT; es-ES/es = es, other es-* = es-MX;
sr with Latn = sr-Latn; Android "in" = id.
Style: ru «вы» (lowercase), sr «ти», pl «ty», el informal (εσύ), fi «sinä», sv/da/nb «du», nl «je», id «kamu», ja です/ます,
zh 你 (spaces around Latin words and numbers), pt-BR «você», pt-PT «tu», es «tú» (+ vosotros), es-MX «tú» (+ ustedes).
Never the dating words (the build refuses them, `BAD`): ru знакомства/свидание, ja 出会い/デート, zh 约会/交友/配对, pl randka, fi treffit,
el ραντεβού/γνωριμίες, pt namoro/encontro, es cita/ligar, id kencan, nl/da/nb/sv date/dating, sr упознавање/љубав.
Numbers: a text can hold plural forms {"one","few","many","other"} (CLDR categories of the language, checked); T picks the form
from {n} (web `Intl.PluralRules`, Android ICU `PluralRules`). Needed for ru/pl/sr where a number agrees with a noun.

Work folder (temporary, removed when round 2 was done; its dating-word lists now live in `i18n/build.mjs` `BAD`): `i18n/work/keys.json`
(frozen order, 1-based), `en-1..4.txt` (to read), `<lang>/NN.json` ({"index": text}), `node i18n/work/merge.mjs <lang> [--show a-b] [--write]`.

Steps (tick when done, commit + push the branch after each):
- [x] 1. Infrastructure: build.mjs, web (head script, LOC, LANG_NAMES, plural T, Greek capitals), Android I18n.kt, pickers
- [x] 2. ru  - [x] 3. sr (+ sr-Latn)  - [x] 4. pl  - [x] 5. el  - [x] 6. fi  - [x] 7. ja  - [x] 8. zh-Hans  - [x] 9. zh-Hant
- [x] 10. pt-BR  - [x] 11. pt-PT  - [x] 12. es review (Spain)  - [x] 13. es-MX  - [x] 14. id  - [x] 15. nl
- [x] 16. da  - [x] 17. sv  - [x] 18. nb
- [x] 19. Second review pass of every language (read every line again, English beside it)
- [x] 20. Account emails (Worker `MAIL_TX`) + `auth.html` in the new languages (sr-Latn made with `latin()`; es = Spain, es-MX new; `auth.html` uses the app's `langOf`; hyphenated words are not broken in titles and buttons; worker `test.mjs` sends both emails in every language). **The Worker is deployed together with the publishing** (it only matters once the apps send the new codes)
- [x] 21. Screens at 420 px in every language (web) + Android `LangShot`; fix overflow (2026-12-17/18: web 15 screens + every
  sheet and gate in all 24 languages, no text cut or past the edge; Android `LangShot` in all 23. Fixed: Android titles on top of
  Save (one-pass `CollapsePage`), MAIN label (`MainLabel`/`fitMain`), units and clock (`{n} km`, `{n} mi`, `{n}h##clock`),
  hidden English labels (title/aria), pose captions (translated on Android, CJK whole pose, 2 lines), no split at a hyphen in
  es/pt/pl/sr (`HYREP`: app, auth.html, emails))
- [x] 22. Tests, docs (CLAUDE.md, PROGRESS.md, whatsnew); remove `i18n/work`; ask the owner about publishing (2026-12-18/22: all
  emulator and browser tests pass (flytest 14/14 after giving its harness the new `okPhoto`), worker `test.mjs` ALL OK, Android
  unit tests 66/66 (`FlyEmulatorTest` again after `webpeer.mjs` got `okPhoto`, `flightsN`, `pushNotify` and the language
  stand-ins, see tests/README.md); the dating-word lists moved from `work/merge.mjs` into the build (`BAD`); unused text
  "Reported by" removed; Android 1.20.56, store notes; the owner decides when to publish, together with the in-app update)

Notes for steps 19 and 21 (found while translating):
- Admin dialogs get `{name}` = the person's name OR the fallback "this person" (`nm` in index.html, `Admin.kt`): check that
  every language reads well with both (ja leaves out さん there; check fi "käyttäjän {name}", ru, sr, pl, el).
  Done 2026-12-18: all 23 read well with both; `cap()` gives the fallback a capital letter at the start, `T` drops the spaces
  around a CJK fallback ("要清空此用户的简介吗？").
- Verify intro examples (web `vExamples` caption `POSES[i][0].split(' ').slice(0, 3)` + "…", Android `Poses.examples`): CJK has no
  spaces, so the whole pose shows + "…"; look at it in ja/zh and shorten by characters if it does not fit.
  Done 2026-12-18: ja/zh show the whole pose in at most 3 lines, the others 3 words + "…" in at most 2 (web `.vex small`, Android
  `PoseExamples`; Android showed the English pose before: now `T(...)`).
- Done 2026-12-17: "Asked:" / "Last warning:" no longer get a hardcoded space + English quotes (`colon()` in both apps).
