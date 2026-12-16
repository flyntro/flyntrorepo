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
- `node i18n/build.mjs` writes `i18n/<lang>.json` (web fetches it; Android gets them as assets through a Gradle copy task)
  and checks: every key used in the code is in the master, every language has every key, placeholders match.
- Web: `T('text', {name})`, static HTML is translated once at start by `i18nDom()` (text nodes + placeholder/title/aria-label);
  language: `localStorage.flyntro_lang`, else `navigator.language`; `<html lang>`; dates with `Intl` in that language;
  country / language names with `Intl.DisplayNames`.
- Android: `T("text", "name" to x)` (object `I18n`, state-backed so Compose redraws on change); language: pref `lang`, else
  `Locale.getDefault()`; dates with that `Locale`; country / language names with `Locale.getDisplayCountry/Language`.
- Style: German "du", French "vous", Spanish "tú", Italian "tu", Turkish polite "siz", Albanian "ti"; no dating words
  (French: no "rencontres"); FLY stays FLY, Flyntro stays Flyntro.

## Checklist
- [ ] 1. Web infra: T(), language detection, dictionary loading, i18nDom, Settings > Display > Language sheet, Intl locale, DisplayNames
- [ ] 2. Web: wrap every user-visible string in T() (script) – go through the whole script top to bottom
- [ ] 3. Android infra: I18n.kt, assets copy task, Settings > Display > Language, Locale for dates, display names
- [ ] 4. Android: wrap every user-visible string in T()
- [ ] 5. build.mjs (extract keys from both apps + static HTML, check)
- [ ] 6. Translations: master strings.jsonl, all keys, 6 languages
- [ ] 7. Review pass 1 (each language, every line)
- [ ] 8. Review pass 2 (each language, every line)
- [ ] 9. Look at the screens in German/French/Turkish/Albanian (long words, 420 px) on web + Android picture tests; fix overflow
- [ ] 10. Tests (web e2e in English still pass; i18n check), docs (CLAUDE.md, PROGRESS.md, whatsnew), publish, delete the scheduled task

## Progress notes
(newest last)
