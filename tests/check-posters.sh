#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/platforms/android-35/android.jar"
test -f "$sdk" || { echo "Android SDK 35 not found" >&2; exit 1; }
base=app/src/main/java/io/github/kinkywonder/animebase
javac -encoding UTF-8 -cp "$sdk" -d "$dest" "$base"/{Provider,CatalogFilters,CatalogQuery}.java tests/AniBasePosterTest.java
java -cp "$dest:$sdk" io.github.kinkywonder.animebase.AniBasePosterTest
