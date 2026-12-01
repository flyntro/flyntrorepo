#!/bin/sh
# Run this before every deploy: gives the app a new version number so open and cached copies update by themselves.
V=$(date -u +%Y%m%d%H%M%S)
cd "$(dirname "$0")" || exit 1
sed -i "s/window.APP_VERSION='[^']*'/window.APP_VERSION='$V'/" index.html
sed -i "s/const CACHE = '[^']*'/const CACHE = 'flyntro-$V'/" sw.js
printf '{"v":"%s"}\n' "$V" > version.json
echo "version $V"
