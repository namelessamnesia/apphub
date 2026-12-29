#!/bin/bash
set -euo pipefail
root=$PWD
assets=$(realpath "$1")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cp nocturne-books/edlab/*.py "$work/"
cd "$work"
mkdir knn
fetch() {
  curl -fsSL --retry 3 --max-time 350 "$1" -o "knn/$2"
  echo "$3  knn/$2" | sha256sum -c -
}
fetch https://codeload.github.com/bshall/knn-vc/zip/refs/heads/master code.zip c1cbe0d87c0e2ccc361cf0c94b065434cff00a4f1a52950e40875ec660a7629b
unzip -q knn/code.zip -d knn
base=https://github.com/bshall/knn-vc/releases/download/v0.1
fetch "$base/WavLM-Large.pt" WavLM-Large.pt 6fb4b3c3e6aa567f0a997b30855859cb81528ee8078802af439f7b2da0bf100f
fetch "$base/prematch_g_02500000.pt" prematch_g_02500000.pt f924c7632c6eaf99004386d62293e124419e33582573552a6ae976eb88ed2dd5
python3 -m venv t
t/bin/pip install -q numpy==1.26.4 scipy onnx==1.17.0
t/bin/pip install -q torch==2.6.0 --index-url https://download.pytorch.org/whl/cpu
t/bin/python ed.py
t/bin/python neutral.py "$assets"
digest=$(sha256sum fixture.bin|cut -d' ' -f1)
# Replace the fingerprint only in the emulator working copy.
sed -i "s/5571ef7ad3336b67f318832b4d784a12f7d59c425e225e36760ff6752c5408d7/$digest/" "$root/nocturne/app/src/main/java/app/nocturne/books/EdVoices.kt"
mv fixture.bin "$root/fixture.bin"
