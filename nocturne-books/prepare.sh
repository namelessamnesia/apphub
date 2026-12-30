#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
test ! -e nocturne || { echo 'Move the existing nocturne folder before preparing a new build.'; exit 1; }
test "$(git hash-object nocturne.zip)" = 37f15dc7f51c44b450a8cf1ef2e3ac87c6ebb5c0
unzip -q nocturne.zip
if [ -f nocturne-books/integration.patch ]; then
  (cd nocturne && patch -p1 --batch --fuzz=0 < ../nocturne-books/integration.patch)
  (cd nocturne && patch -p1 --batch --fuzz=0 < ../nocturne-books/playback.patch)
  if [ -f nocturne-books/startup-recovery.patch ]; then
    (cd nocturne && patch -p1 --batch --fuzz=0 < ../nocturne-books/startup-recovery.patch)
  fi
  cp -R nocturne-books/src/. nocturne/app/src/
fi
bash nocturne-books/voices.sh nocturne
bash nocturne-books/fonts.sh nocturne
bash nocturne-voices/build.sh nocturne/app/src/main/assets/silero
