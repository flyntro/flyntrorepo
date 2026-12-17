# Translations: plan and progress (owner, 2026-12-16)

The owner asked (Albanian, 2026-12-16): add **Albanian (sq), Spanish (es), French (fr), German (de), Italian (it), Turkish (tr)**
to the web app and the Android app, word for word, every translation checked twice, no spelling mistakes.
A language picker in **Settings > Display** (web + Android). At start the app follows the phone's language;
if Flyntro does not have that language, it uses English. When everything is done: publish automatically
(`./bump-version.sh`, commit, push the branch and `main`), delete the scheduled task `trig_01QSHULEdysYGF1S3WgtQJrW`
(hourly check-in that resumes this work if a usage limit stopped the session), tell the owner in Albanian.

Not translated on purpose: Terms and Privacy pages (English stays the official text), download.html / 404.html,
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
