#!/usr/bin/env bash
# Official public weights only. The user's recordings never take part in a CI build.
set -euo pipefail
dst="$1"
mkdir -p "$dst/openvoice"
rev=74a1d147b17a8c3092dd5430504bd83ef6c7eb23
weights=f36e7edfe1684461a8343844af60babc2efbb727
get() { curl --retry 3 --connect-timeout 15 --max-time 200 -fsSL "$1" -o "$2"; }
# The same pinned Git object is available from multiple hosts. Fetch only
# the six upstream files needed for export, even on the archive fallback.
upstream(){
  local file="$1" out="$2"
  echo "OpenVoice $file"
  get "https://raw.githubusercontent.com/myshell-ai/OpenVoice/$rev/$file" "$out" ||
    get "https://cdn.jsdelivr.net/gh/myshell-ai/OpenVoice@$rev/$file" "$out" || {
      [[ -s "$dst/source.zip" ]] ||
        get "https://codeload.github.com/myshell-ai/OpenVoice/zip/$rev" "$dst/source.zip" || return 1
      unzip -p "$dst/source.zip" "OpenVoice-$rev/$file" > "$out"
    }
  test -s "$out"
}
for mod in models commons modules transforms attentions; do
  upstream "openvoice/$mod.py" "$dst/openvoice/$mod.py"
done
upstream LICENSE "$dst/OPENVOICE.txt"
get "https://huggingface.co/myshell-ai/OpenVoiceV2/resolve/$weights/converter/checkpoint.pth" "$dst/weights.pth" ||
  get "https://myshell-public-repo-host.s3.amazonaws.com/openvoice/checkpoints_v2_0417.zip" "$dst/release.zip"
if [[ -f "$dst/release.zip" ]]; then
  unzip -p "$dst/release.zip" '*/converter/checkpoint.pth' > "$dst/weights.pth"
fi
echo "9652c27e92b6b2a91632590ac9962ef7ae2b712e5c5b7f4c34ec55ee2b37ab9e  $dst/weights.pth" | sha256sum -c -
