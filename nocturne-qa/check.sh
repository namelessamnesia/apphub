#!/bin/bash
set -euo pipefail
adb install -r -t nocturne/app/build/outputs/apk/debug/app-debug.apk
adb install -r -t nocturne/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w app.nocturne.debug.test/androidx.test.runner.AndroidJUnitRunner | tee qa-result.txt
adb logcat -d -s BookTest:I AndroidRuntime:E ExoPlayerImplInternal:E sherpa-onnx:E | tail -100
mkdir -p screens
adb pull /sdcard/Android/data/app.nocturne.debug/files/qa/. screens/ || true
grep -Fq 'OK (1 test)' qa-result.txt
