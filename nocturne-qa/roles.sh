#!/bin/bash
set -euo pipefail
adb install -r -t nocturne/app/build/outputs/apk/debug/app-debug.apk
adb install -r -t nocturne/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
runner=app.nocturne.debug.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -e class app.nocturne.books.BookPlaybackTest#rolePlayback "$runner" | tee roles.txt
adb logcat -d -s BookTest:I ExoPlayerImplInternal:E | tail -40
grep -q 'OK (1 test)' roles.txt
