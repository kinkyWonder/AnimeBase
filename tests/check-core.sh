#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
base=app/src/main/java/io/github/kinkywonder/animebase
javac -encoding UTF-8 -d "$dest" "$base"/{AnixartCsv,TitleMatch,CatalogFilters,CatalogQuery,CatalogPolicy,CatalogPager,PosterWindow,PendingExport,RatingMath,AniBaseExport}.java \
  tests/{AniBaseCoreTest,AniBaseExportTest,CatalogCoreTest,AniBaseReliabilityTest}.java
java -cp "$dest" io.github.kinkywonder.animebase.AniBaseCoreTest "$@"
java -cp "$dest" io.github.kinkywonder.animebase.AniBaseExportTest
java -cp "$dest" io.github.kinkywonder.animebase.CatalogCoreTest
java -cp "$dest" io.github.kinkywonder.animebase.AniBaseReliabilityTest "$dest"
