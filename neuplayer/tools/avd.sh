#!/usr/bin/env bash
set -euo pipefail
api="$1"
image="system-images;android-$api;google_apis;x86_64"
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
export ANDROID_AVD_HOME="$RUNNER_TEMP/avd"
if [[ "$2" == "boot" ]]; then
mkdir -p "$ANDROID_AVD_HOME"
if [[ ! -w /dev/kvm ]]; then
  sudo chown "$(id -u)" /dev/kvm
fi
echo "EMU installing $image"
sdkmanager --install 'emulator' "$image" > "$RUNNER_TEMP/sdk.log" 2>&1 || { tail -c 1700 "$RUNNER_TEMP/sdk.log"; exit 1; }
echo no | avdmanager create avd --force --name neu --package "$image" --device pixel_4 --path "$ANDROID_AVD_HOME/neu.avd"
test -f "$ANDROID_AVD_HOME/neu.avd/config.ini"
printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-%s\n' "$ANDROID_AVD_HOME/neu.avd" "$api" > "$ANDROID_AVD_HOME/neu.ini"
emulator -list-avds | grep -x neu
emulator -accel-check
adb start-server
nohup emulator -avd neu -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu swiftshader_indirect -accel on -memory 2450 -cores 2 -camera-front none -camera-back none < /dev/null > "$RUNNER_TEMP/avd.log" 2>&1 &
pid=$!
for i in $(seq 1 120); do
  if ! kill -0 "$pid" 2>/dev/null; then tail -45 "$RUNNER_TEMP/avd.log"; exit 1; fi
  if [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == "1" ]]; then break; fi
  sleep 2
done
if [[ "$(timeout 5 adb shell getprop sys.boot_completed | tr -d '\r')" != "1" ]]; then tail -45 "$RUNNER_TEMP/avd.log"; exit 1; fi
echo "EMU Android $(adb shell getprop ro.build.version.release) API $(adb shell getprop ro.build.version.sdk) ABI $(adb shell getprop ro.product.cpu.abilist)"
adb shell input keyevent 82
adb shell settings put system screen_off_timeout 1800000
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell wm size 800x1560
adb shell wm density 330
adb shell cmd connectivity airplane-mode enable || true
adb shell svc wifi disable
adb shell svc data disable
exit 0
fi
trap 'adb emu kill >/dev/null 2>&1 || true' EXIT
echo "EMU active API $(adb shell getprop ro.build.version.sdk)"
adb shell input keyevent 82
adb logcat -c
pkg=com.example.neuplayer
tests="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
sdk=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
perm=android.permission.READ_EXTERNAL_STORAGE
if [[ "$sdk" -ge 33 ]]; then perm=android.permission.READ_MEDIA_AUDIO; fi
apk=$(find app/build/outputs/apk/release -name '*.apk' | head -1)
testapk=$(find app/build/outputs/apk/androidTest/release -name '*.apk' | head -1)
adb install -r -t "$apk"
adb install -r -t "$testapk"
echo "EMU installed $(adb shell dumpsys package "$pkg" | grep 'versionName=' | head -1)"
adb shell pm set-permission-flags "$pkg" "$perm" user-set user-fixed || true
if [[ "$sdk" -ge 33 ]]; then adb shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS; fi
failed=0
run_case() {
  local cls="$1"
  echo "EMU suite $cls"
  local log="$RUNNER_TEMP/$cls.log"
  timeout 240 adb shell am instrument -w -e class "$pkg.$cls" "$tests" | tee "$log" || failed=1
  if ! grep -Eq '^OK \([0-9]+ tests?\)' "$log"; then failed=1; fi
  adb shell am force-stop "$pkg"
}
run_case NoPermissionTest
adb shell pm clear-permission-flags "$pkg" "$perm" user-set user-fixed || true
adb shell pm grant "$pkg" "$perm"
if [[ "$sdk" -eq 28 ]]; then adb shell pm grant "$pkg" android.permission.WRITE_EXTERNAL_STORAGE; fi
run_case PlayerDeviceTest
run_case RestartDeviceTest
adb logcat -d -b crash -v brief > "$RUNNER_TEMP/crashes"
if grep -q "$pkg" "$RUNNER_TEMP/crashes"; then
  tail -100 "$RUNNER_TEMP/crashes"
  failed=1
fi
adb logcat -b events -d | grep -E 'am_(anr|crash).*com.example.neuplayer' > "$RUNNER_TEMP/events" || true
if [[ -s "$RUNNER_TEMP/events" ]]; then cat "$RUNNER_TEMP/events"; failed=1; fi
adb logcat -d -s NeuTest:I '*:S' | tail -65
echo "EMU failed=$failed"
exit "$failed"
