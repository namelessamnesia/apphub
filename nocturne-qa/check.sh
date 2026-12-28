#!/bin/bash
set -euo pipefail
adb install -r -t nocturne/app/build/outputs/apk/debug/app-debug.apk
adb install -r -t nocturne/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
runner=app.nocturne.debug.test/androidx.test.runner.AndroidJUnitRunner
# One emulated device. Each am instrument invocation starts a clean process.
# Verify all result files only after retrieving the audio and UI evidence.
adb shell am instrument -w -e class app.nocturne.books.LanguageTest "$runner" | tee language-result.txt
mkdir -p language
adb pull /sdcard/Android/data/app.nocturne.debug/files/qa/. language/ || true
adb shell am instrument -w -e class app.nocturne.books.OnlinePlaybackTest "$runner" | tee online-result.txt
adb shell am instrument -w -e class app.nocturne.books.BookPlaybackTest#readAndListen "$runner" | tee qa-result.txt
adb shell am instrument -w -e class app.nocturne.books.TelevisionTest "$runner" | tee tv-result.txt
# Capture the UI before long synthesis checks. Keep all failure reports.
mkdir -p screens
adb pull /sdcard/Android/data/app.nocturne.debug/files/qa/. screens/ || true
adb shell am instrument -w -e class app.nocturne.books.BookPlaybackTest#voicesAndChapters "$runner" | tee voices-result.txt
adb logcat -d -s BookTest:I OnlineTest:I AndroidRuntime:E ExoPlayerImplInternal:E sherpa-onnx:E | tail -100
mkdir -p screens
adb pull /sdcard/Android/data/app.nocturne.debug/files/qa/. screens/ || true
grep -Fq 'OK (1 test)' language-result.txt
grep -Fq 'OK (1 test)' qa-result.txt
grep -Fq 'OK (1 test)' voices-result.txt
grep -Fq 'OK (1 test)' tv-result.txt
grep -Fq 'OK (1 test)' online-result.txt
test -s screens/youtube-status.txt
if grep -q '^BLOCKED' screens/youtube-status.txt; then
  echo "::warning::The live YouTube check was inconclusive. See youtube-status.txt."
fi
cat screens/youtube-status.txt >> "$GITHUB_STEP_SUMMARY"
