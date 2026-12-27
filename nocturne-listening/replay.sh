#!/usr/bin/env bash
set -eu
d=nocturne-books/src/main/java/app/nocturne/books
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
{ echo 'package app.nocturne.books'; echo 'import java.nio.*'; echo 'import kotlin.math.*'; sed -n '/^fun wave(/,/^}/p' "$d/Narration.kt"; } > "$tmp/Wave.kt"
kotlinc "$d/ProfileAudio.kt" "$tmp/Wave.kt" nocturne-listening/Replay.kt -d "$tmp/replay.jar"
kotlin -cp "$tmp/replay.jar" app.nocturne.books.ReplayKt "$1" "$2"
