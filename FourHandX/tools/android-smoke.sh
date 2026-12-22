#!/usr/bin/env bash
set -euo pipefail
# Isolated emulator only. Refuse to touch an existing installation or a real phone.
[[ "$(adb shell getprop ro.boot.qemu | tr -d '\r')" = "1" ]] || [[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1" ]]
if adb shell pm path com.fourhand.app | grep -q '^package:'; then
  echo "Expected a fresh emulator" >&2
  exit 1
fi
mkdir -p screens
adb exec-out screencap -p >screens/system.png
adb install -t legacy.apk
adb shell run-as com.fourhand.app mkdir -p files
adb shell -T 'run-as com.fourhand.app sh -c "cat > files/progress.json"' <<'JSON'
{"profile":{"name":"Legacy","onboarded":true,"theme":1},"favorites":["s0-01"],"completed":["s0-01"],"notes":{"s0-01":"Hello"},"log":{"19990":120},"entries":[{"id":"first","ts":1727140000000,"lesson":"s0-01","kind":"TEXT","sec":120,"self":[1,2],"note":"Test","fav":true}]}
JSON
roundtrip() {
  adb shell am start -W -n com.fourhand.app/.MainActivity
  sleep 3
  adb exec-out screencap -p >"screens/$1.png"
  adb shell input keyevent KEYCODE_HOME
  sleep 2
  adb shell run-as com.fourhand.app cat files/progress.json >"$1.json"
  adb shell am force-stop com.fourhand.app
}
roundtrip original
adb install -r -t Fourhand-X.apk
roundtrip upgraded
python3 - <<'PYCODE'
import json
old, new = (json.load(open(name + ".json")) for name in ("original","upgraded"))
assert "manualArea" in old["profile"] and "tasksDone" not in old and "tasksDone" in new
assert old["profile"]["name"] == "Legacy" and old["profile"]["onboarded"]
assert old["completed"] == ["s0-01"] and old["favorites"] == ["s0-01"]
assert old["notes"]["s0-01"] == "Hello" and old["log"]["19990"] == 120
assert old["entries"][0]["self"] == [1,2] and old["entries"][0]["fav"]
for key in old:
    assert old[key] == new[key], key
print("Upgrade from 1.0.2 preserved profile, journal, favorites, lesson, notes and time")
PYCODE
# Reset only the test app installed above before testing the new-user flow.
adb shell pm clear com.fourhand.app
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.fourhand.app.test/androidx.test.runner.AndroidJUnitRunner | tee screens/tests.txt
for screen in today round trace sheet themes dark lesson speed; do
  if adb shell run-as com.fourhand.app test -f "files/$screen.png"; then
    adb exec-out run-as com.fourhand.app cat "files/$screen.png" >"screens/$screen.png"
  fi
done
grep -Fq 'OK (4 tests)' screens/tests.txt
