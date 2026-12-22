#!/bin/sh
# Run this before every deploy: gives the app a new build number so open and cached copies update by themselves,
# and copies the release version people see (major.minor.patch, from android/app/build.gradle.kts) into the web app.
# Release version rule (owner, 2026-12-22): new features = middle number (1.1.0), fixes only = last number (1.0.1),
# the first number only when the owner says so. Change it in build.gradle.kts (versionName fallback), nowhere else.
V=$(date -u +%Y%m%d%H%M%S)
cd "$(dirname "$0")" || exit 1
R=$(sed -n 's/.*versionName = .*getOrElse("\([0-9.]*\)").*/\1/p' android/app/build.gradle.kts)
[ -n "$R" ] || { echo "release version not found in android/app/build.gradle.kts"; exit 1; }
sed -i "s/window.APP_VERSION='[^']*'/window.APP_VERSION='$V'/" index.html
sed -i "s/window.APP_RELEASE='[^']*'/window.APP_RELEASE='$R'/" index.html
sed -i "s/const CACHE = '[^']*'/const CACHE = 'flyntro-$V'/" sw.js
printf '{"v":"%s"}\n' "$V" > version.json
echo "version $R (build $V)"
