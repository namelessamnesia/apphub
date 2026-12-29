#!/bin/bash
set -euo pipefail
adb install -r -t nocturne/app/build/outputs/apk/debug/app-debug.apk
adb install -r -t nocturne/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
runner=app.nocturne.debug.test/androidx.test.runner.AndroidJUnitRunner
failed=0
for row in edSix:ed rolePlayback:roles secondBookPlayback:fixture secondBookPlayback:live; do
  adb shell pm clear app.nocturne.debug
  if [[ "$row" == edSix:ed ]]; then
    adb shell run-as app.nocturne.debug mkdir -p files
    adb shell -T run-as app.nocturne.debug dd of=files/fixture.bin bs=65536 <fixture.bin
  fi
  adb logcat -c
  adb shell am instrument -w -e source "${row#*:}" -e class "app.nocturne.books.BookPlaybackTest#${row%:*}" "$runner" | tee roles.txt
  adb logcat -d -s BookTest:I CatalogImport:W ExoPlayerImplInternal:E | tail -18
  grep -q 'OK (1 test)' roles.txt || failed=1
done
exit "$failed"
