#!/bin/bash
# Компиляция и запуск чистого Kotlin-кода (analysis/) на JVM без Android. Использует компилятор из Gradle.
# Использование: tools/kc.sh <outdir> <файлы .kt...>   (затем: java -cp out:stdlib MainKt)
L=$(ls -d /opt/gradle-*/lib | head -1)
CP="$L/kotlin-compiler-embeddable-2.0.21.jar:$L/kotlin-stdlib-2.0.21.jar:$L/kotlin-script-runtime-2.0.21.jar:$L/kotlin-reflect-2.0.21.jar:$L/kotlin-daemon-embeddable-2.0.21.jar:$L/trove4j-1.0.20200330.jar:$L/annotations-24.0.1.jar:$L/kotlinx-coroutines-core-jvm-1.6.4.jar"
OUT=$1; shift
mkdir -p "$OUT"
java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$L/kotlin-stdlib-2.0.21.jar" -jvm-target 17 -d "$OUT" "$@" 2>&1 | grep -v -E "^Picked up|warning:" ; exit ${PIPESTATUS[0]}
