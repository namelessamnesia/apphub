#!/bin/bash
# Компиляция движка + тестового прогона и запуск на синтетических снимках: tools/run_synth.sh <каталог со снимками> [defects|photo|elems|page|all]
cd "$(dirname "$0")/.."
OUT=${OUTDIR:-/tmp/fh_out}
tools/kc.sh $OUT app/src/main/java/com/fourhand/app/analysis/*.kt app/src/test/kotlin/SynthRun.kt || exit 1
L=$(ls -d /opt/gradle-*/lib | head -1)
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Djava.awt.headless=true -cp "$OUT:$L/kotlin-stdlib-2.0.21.jar" SynthRunKt "$@" 2>&1 | grep -v "^Picked up"
