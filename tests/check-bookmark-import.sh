#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
base=app/src/main/java/io/github/kinkywonder/animebase
# The planner runs on plain Java with a fake clock and provider; this keeps the
# Android database and live Shikimori out of test runs.
cat > "$dest/NativeLibrary.java" <<'JAVA'
package io.github.kinkywonder.animebase;
import java.io.IOException;
import java.util.List;
final class NativeLibrary {
    static final class Entry {
        final String id;
        Entry(String id){this.id=id;}
    }
    final String host="";
    final boolean adultEnabled=false;
    List<List<TitleMatch.Candidate<Entry>>> bookmarkCandidates(String host,List<String> queries,
            boolean allowAdult)throws IOException{throw new AssertionError("Inject a provider for the core test.");}
}
JAVA
javac -encoding UTF-8 -d "$dest" "$base"/{AnixartCsv,TitleMatch,BookmarkImport}.java \
  "$dest/NativeLibrary.java" tests/BookmarkImportTest.java
java -cp "$dest" io.github.kinkywonder.animebase.BookmarkImportTest
