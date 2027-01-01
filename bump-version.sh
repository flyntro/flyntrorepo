#!/bin/sh
# Run this before every deploy: gives the app a new build number so open and cached copies update by themselves,
# and copies the release version people see (major.minor.patch, from android/app/build.gradle.kts) into the web app.
# Release version rule (owner, 2026-12-22): new features = middle number (1.1.0), fixes only = last number (1.0.1),
# the first number only when the owner says so. Change it in build.gradle.kts (versionName fallback), nowhere else.
V=$(date -u +%Y%m%d%H%M%S)
cd "$(dirname "$0")" || exit 1
# Everything in the root of the repository is served at flyntro.com, so a file nobody planned must not get there (2026-12-30: a page saved
# during a test was public for some hours). A new file of the website: add it to this list. A file that is not for the website: here and in _config.yml.
KNOWN=" .github .gitignore 404.html AUDIT.md CLAUDE.md CNAME README.md SECURITY-AUDIT.md _config.yml android appcheck-check.md auth-worker auth.html
 bump-version.sh child-safety.html delete-account.html desktop.html download.html favicon.ico firebase.json firestore.indexes.json firestore.rules fonts i18n icons
 index.html jet landing lib manifest.webmanifest photos-worker play-store privacy.html robots.txt sitemap.xml sw.js terms.html tests version.json
 da.html de.html el.html es-419.html es.html fi.html fr.html id.html it.html ja.html nl.html no.html pl.html pt-br.html pt.html ru.html sq.html sr.html sv.html tr.html zh-cn.html zh-tw.html "
for f in $(git ls-files -co --exclude-standard | cut -d/ -f1 | sort -u); do
  echo "$KNOWN" | tr -s ' \n' '\n' | grep -qxF -- "$f" || { echo "not published: \"$f\" in the root of the website is unknown (see KNOWN in bump-version.sh)"; exit 1; }
done
R=$(sed -n 's/.*versionName = .*getOrElse("\([0-9.]*\)").*/\1/p' android/app/build.gradle.kts)
[ -n "$R" ] || { echo "release version not found in android/app/build.gradle.kts"; exit 1; }
sed -i "s/window.APP_VERSION='[^']*'/window.APP_VERSION='$V'/" index.html
sed -i "s/window.APP_RELEASE='[^']*'/window.APP_RELEASE='$R'/" index.html
sed -i "s/const CACHE = '[^']*'/const CACHE = 'flyntro-$V'/" sw.js
printf '{"v":"%s"}\n' "$V" > version.json
echo "version $R (build $V)"
