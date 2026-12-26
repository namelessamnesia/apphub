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
aar=app/libs/sherpa-onnx-2.0.4.aar
get "$release/v2.0.4/sherpa-onnx-2.0.4.aar" "$aar"
echo "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc  $aar" | sha256sum -c -
get "$release/tts-models/$model.tar.bz2" "$tmp/speech.tar.bz2"
echo "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427  $tmp/speech.tar.bz2" | sha256sum -c -
tar -xjf "$tmp/speech.tar.bz2" -C "$tmp"
dir=app/src/main/assets/speech
mkdir -p "$dir"
ls -lh "$tmp/$model"
for name in duration_predictor.int8.onnx text_encoder.int8.onnx vector_estimator.int8.onnx vocoder.int8.onnx voice.bin unicode_indexer.bin tts.json; do
  cp "$tmp/$model/$name" "$dir/"
done
if grep -q 'Attachment A' "$tmp/$model/LICENSE" 2>/dev/null; then
  cp "$tmp/$model/LICENSE" "$dir/LICENSE.txt"
else
  get https://huggingface.co/supertone-oss-archive/supertonic-3/resolve/main/LICENSE "$dir/LICENSE.txt"
fi
grep -q 'Attachment A' "$dir/LICENSE.txt"
cp "$tmp/$model/LICENSE" "$dir/MODEL-CODE.txt"
get https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v2.0.4/LICENSE "$dir/SHERPA.txt"
get https://raw.githubusercontent.com/microsoft/onnxruntime/v1.22.0/LICENSE "$dir/ORT.txt"
