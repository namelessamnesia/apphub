#!/bin/bash
set -euo pipefail
adb install -r -t nocturne/app/build/outputs/apk/debug/app-debug.apk
adb install -r -t nocturne/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
runner=app.nocturne.debug.test/androidx.test.runner.AndroidJUnitRunner
for url in https://raw.githubusercontent.com/namelessamnesia/apphub/research/catalog-replay/nocturne-qa/replay.fb2 https://flibusta.is/b/249311/fb2/opds; do
  adb shell pm clear app.nocturne.debug
  adb logcat -c
  adb shell am instrument -w -e source "$url" -e class app.nocturne.books.BookPlaybackTest#readAndListen "$runner" | tee probe.log
  adb logcat -d -s ProbeState:I BookTest:I ExoPlayerImplInternal:E | tail -60
  grep -q 'OK (1 test)' probe.log || failed=1
done
exit ${failed:-0}
