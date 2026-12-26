#!/usr/bin/env bash
# Download pinned libraries and the offline Russian speech pack at build time only.
set -euo pipefail
cd "$1"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
get() { curl -fsSL --retry 3 --connect-timeout 20 --max-time 300 "$1" -o "$2"; }
release=https://github.com/k2-fsa/sherpa-onnx/releases/download
model=sherpa-onnx-supertonic-3-tts-int8-2026-05-11
mkdir -p app/libs
aar=app/libs/sherpa-onnx-1.13.8.aar
get "$release/v1.13.8/sherpa-onnx-static-link-onnxruntime-1.13.8.aar" "$aar"
echo "b22c3fc1b6a45666d28892bb2f7694beeb77a8362d7ebd77c1a5431ec9435471  $aar" | sha256sum -c -
# The upstream static package still ships a dynamic fallback for 32-bit x86.
# AGP checks for collisions before applying our 64-bit ABI filter.
zip -qd "$aar" "jni/x86/*" "jni/armeabi-v7a/*"
get "$release/tts-models/$model.tar.bz2" "$tmp/speech.tar.bz2"
echo "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427  $tmp/speech.tar.bz2" | sha256sum -c -
tar -xjf "$tmp/speech.tar.bz2" -C "$tmp"
dir=app/src/main/assets/speech
mkdir -p "$dir"
ls -lh "$tmp/$model"
for name in duration_predictor.int8.onnx text_encoder.int8.onnx vector_estimator.int8.onnx vocoder.int8.onnx voice.bin unicode_indexer.bin tts.json; do
  cp "$tmp/$model/$name" "$dir/"
done
# Pinned verbatim notices from the verified build. Keep both model and engine licenses.
grep -q "Attachment A" "$dir/LICENSE.txt"
test -s "$dir/SHERPA.txt" && test -s "$dir/ORT.txt"
cp "$tmp/$model/LICENSE" "$dir/MODEL-CODE.txt"
