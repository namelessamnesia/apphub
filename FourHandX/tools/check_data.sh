#!/bin/bash
# Проверка слоя данных на JVM без Android: загрузка настоящего контента, хранилище прогресса, статистика, AppViewModel.
# Android-классы подменены заглушками (tools/jvmcheck/stubs). Нужны: JDK 17+, интернет при первом запуске
# (компилятор Kotlin 2.0.21 и библиотеки скачиваются в ~/.cache/fourhand-tools).
#   tools/check_data.sh            — запустить проверки
#   FH_SKIP_TIMERS=1 ...           — без проверок таймера (длятся ~11 с)
set -eo pipefail
cd "$(dirname "$0")/.."
CACHE=${FH_TOOLS:-$HOME/.cache/fourhand-tools}
OUT=${OUTDIR:-/tmp/fh_check}
mkdir -p "$CACHE" "$OUT"

KOTLINC=${KOTLINC:-$(command -v kotlinc || true)}
if [ -z "$KOTLINC" ]; then
  if [ ! -x "$CACHE/kotlinc/bin/kotlinc" ]; then
    echo "скачиваю компилятор Kotlin 2.0.21…"
    curl --retry 3 -fsSL -o "$CACHE/kotlin.zip" https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip
    unzip -q -o "$CACHE/kotlin.zip" -d "$CACHE"
  fi
  KOTLINC="$CACHE/kotlinc/bin/kotlinc"
fi
fetch_lib() {
  if [ ! -s "$CACHE/$1.jar" ]; then
    curl --retry 3 -fsSL -o "$CACHE/$1.tmp" "https://repo.maven.apache.org/maven2/$2"
    mv "$CACHE/$1.tmp" "$CACHE/$1.jar"
  fi
}
fetch_lib json-20240303 org/json/json/20240303/json-20240303.jar
fetch_lib coroutines-1.8.1 org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.8.1/kotlinx-coroutines-core-jvm-1.8.1.jar
CP="$OUT/j:$CACHE/json-20240303.jar:$CACHE/coroutines-1.8.1.jar"
rm -rf "$OUT/j" "$OUT/k"; mkdir -p "$OUT/j" "$OUT/k"
javac -nowarn -d "$OUT/j" $(find tools/jvmcheck/stubs -name '*.java')
A=app/src/main/java/com/fourhand/app
TIMERS=tools/jvmcheck/TimerTests.kt
[ -n "$FH_SKIP_TIMERS" ] && TIMERS=tools/jvmcheck/TimerTestsStub.kt
[ -f "$TIMERS" ] || TIMERS=tools/jvmcheck/TimerTestsStub.kt
"$KOTLINC" -nowarn -cp "$CP" -include-runtime \
  $A/analysis/*.kt $A/data/Store.kt $A/data/Content.kt $A/Stats.kt $A/Coach.kt $A/AppViewModel.kt \
  tools/jvmcheck/stubs/LifecycleStubs.kt tools/jvmcheck/stubs/ReminderStub.kt tools/jvmcheck/DataCheck.kt "$TIMERS" \
  -d "$OUT/check.jar"
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT/check.jar:$CP" DataCheckKt
