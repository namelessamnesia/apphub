#!/usr/bin/env bash
set -euo pipefail
out="$1"
mkdir -p "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
dir="$HOME/.cache/nocturne-voices"
mkdir -p "$dir"
src="$dir/ru-v56.pt"
sha=04cc9b1d08ce38bcaa9d02c488d80d3e6806d17f7eaa7c95982f36a3cbf50b2e
if [[ ! -f "$src" ]] || ! echo "$sha  $src" | sha256sum -c - --status 2>/dev/null; then
  curl -fLsS --retry 5 --retry-all-errors --connect-timeout 20 --max-time 240 https://models.silero.ai/models/tts/ru/v5_6_ru.pt -o "$tmp/download"
  echo "$sha  $tmp/download" | sha256sum -c -
  mv "$tmp/download" "$src"
fi
echo "$sha  $src" | sha256sum -c -
python3 -m venv "$tmp/env"
source "$tmp/env/bin/activate"
pip install -q numpy==1.26.4
pip install -q torch==2.1.2 --index-url https://download.pytorch.org/whl/cpu
python3 -u "$(dirname "$0")/export.py" "$src" "$out"
if [[ "$out" == samples ]]; then exit 0; fi
profiles="$(dirname "$0")/../nocturne-profiles"
bash "$profiles/fetch.sh" "$tmp/ov"
pip install -q onnx==1.16.1 onnxruntime==1.22.1
python3 -u "$profiles/export.py" "$tmp/ov" "$out" --desktop
# Keep the Java JNI and its own runtime together, isolated from sherpa-onnx.
aar=nocturne/app/libs/ort-java.aar
artifact=com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar
runtime="$dir/ort-1.22.0.aar"
runtime_hash=04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2
if [[ ! -f "$runtime" ]] || ! echo "$runtime_hash  $runtime" | sha256sum -c - --status; then
  for mirror in https://repo.maven.apache.org/maven2 https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2; do
    echo "Checking Android Runtime 1.22.0 from $mirror"
    if curl -fsSL --retry 2 --retry-max-time 35 --connect-timeout 15 --max-time 180 "$mirror/$artifact" -o "$tmp/runtime" &&
       echo "$runtime_hash  $tmp/runtime" | sha256sum -c -; then
      mv "$tmp/runtime" "$runtime"
      break
    fi
  done
fi
echo "$runtime_hash  $runtime" | sha256sum -c -
cp "$runtime" "$aar"
python3 "$(dirname "$0")/isolate_ort.py" "$aar"
rm "$out/colour.ptl"
cp "$out/OPENVOICE.txt" "$out/../speech/OPENVOICE.txt"
if [[ "${NOCTURNE_QA_FAMILY:-0}" == 1 ]]; then
  test -s "$out/../family.nvoice"
  if [[ "${GITHUB_WORKFLOW:-}" == "Nocturne • Role playback test" ]]; then
    bash nocturne-books/edlab/fixture.sh "$out"
  fi
  rm -f "$out"/*.wav
fi
rm "$out/OPENVOICE.txt" "$out/profile.ptl"
du -sh "$out"/*
if [[ "${NOCTURNE_PIPER:-${NOCTURNE_QA_FAMILY:-0}}" == 1 ]]; then
  python3 "$(dirname "$0")/piper.py" "$out/../piper"
fi
