#!/bin/bash
# Проверка слоя данных на JVM без Android: загрузка настоящего контента, хранилище прогресса, статистика, AppViewModel.
# Android-классы подменены заглушками (tools/jvmcheck/stubs). Нужны: JDK 17+, интернет при первом запуске
# (компилятор Kotlin 2.0.21 и исходники org.json скачиваются с GitHub в ~/.cache/fourhand-tools).
#   tools/check_data.sh            — запустить проверки
#   FH_SKIP_TIMERS=1 ...           — без проверок таймера (длятся ~11 с)
set -e
cd "$(dirname "$0")/.."
CACHE=${FH_TOOLS:-$HOME/.cache/fourhand-tools}
OUT=${OUTDIR:-/tmp/fh_check}
mkdir -p "$CACHE" "$OUT"

KOTLINC=${KOTLINC:-$(command -v kotlinc || true)}
if [ -z "$KOTLINC" ]; then
  if [ ! -x "$CACHE/kotlinc/bin/kotlinc" ]; then
    echo "скачиваю компилятор Kotlin 2.0.21…"
    curl -sL -o "$CACHE/kotlin.zip" https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip
    unzip -q -o "$CACHE/kotlin.zip" -d "$CACHE"
  fi
  KOTLINC="$CACHE/kotlinc/bin/kotlinc"
fi
KLIB=$(dirname "$(dirname "$KOTLINC")")/lib
[ -d "$KLIB" ] || KLIB="$CACHE/kotlinc/lib"

if [ ! -d "$CACHE/orgjson" ]; then
  echo "собираю org.json из исходников…"
  curl -sL -o "$CACHE/json.zip" https://codeload.github.com/stleary/JSON-java/zip/refs/tags/20240303
  unzip -q -o "$CACHE/json.zip" -d "$CACHE/jsonsrc"
  mkdir -p "$CACHE/orgjson"
  javac -nowarn -d "$CACHE/orgjson" "$CACHE"/jsonsrc/*/src/main/java/org/json/*.java
fi

rm -rf "$OUT/j" "$OUT/k"; mkdir -p "$OUT/j" "$OUT/k"
javac -nowarn -d "$OUT/j" $(find tools/jvmcheck/stubs -name '*.java')
A=app/src/main/java/com/fourhand/app
TIMERS=tools/jvmcheck/TimerTests.kt
[ -n "$FH_SKIP_TIMERS" ] && TIMERS=tools/jvmcheck/TimerTestsStub.kt
[ -f "$TIMERS" ] || TIMERS=tools/jvmcheck/TimerTestsStub.kt
"$KOTLINC" -nowarn -cp "$OUT/j:$CACHE/orgjson:$KLIB/kotlinx-coroutines-core-jvm.jar" \
  $A/analysis/*.kt $A/data/Store.kt $A/data/Content.kt $A/Stats.kt $A/Coach.kt $A/AppViewModel.kt \
  tools/jvmcheck/stubs/LifecycleStubs.kt tools/jvmcheck/stubs/ReminderStub.kt tools/jvmcheck/DataCheck.kt "$TIMERS" \
  -d "$OUT/k" 2>&1 | grep -v -E "^warning|^Picked up" || true
[ -f "$OUT/k/DataCheckKt.class" ] || { echo "ОШИБКА: проверки не скомпилировались (см. сообщения выше)"; exit 1; }
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT/k:$OUT/j:$CACHE/orgjson:$KLIB/kotlin-stdlib.jar:$KLIB/kotlinx-coroutines-core-jvm.jar" DataCheckKt 2>&1 | grep -v "^Picked up"
exit ${PIPESTATUS[0]}
