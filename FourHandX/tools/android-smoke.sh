#!/usr/bin/env bash
set -euo pipefail
mkdir -p screens
adb install -r -t Fourhand-X.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.fourhand.app.test/androidx.test.runner.AndroidJUnitRunner | tee screens/tests.txt
for screen in today round trace sheet themes dark lesson; do
  if adb shell run-as com.fourhand.app test -f "files/$screen.png"; then
    adb exec-out run-as com.fourhand.app cat "files/$screen.png" >"screens/$screen.png"
  fi
done
grep -Fq 'OK (3 tests)' screens/tests.txt
