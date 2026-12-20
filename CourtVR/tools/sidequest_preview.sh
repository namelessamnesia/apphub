#!/usr/bin/env bash
# Run after the FPS export. Never sign the FPS package with a preview key.
set -euo pipefail
cd "$GITHUB_WORKSPACE/CourtVR"
bt=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
pkg="com.namelessamnesia.courtvr.preview.b${GITHUB_RUN_NUMBER}a${GITHUB_RUN_ATTEMPT}"
name="Court VR Preview $GITHUB_RUN_NUMBER"
out="$GITHUB_WORKSPACE/CourtVR-SideQuest-$GITHUB_RUN_NUMBER.apk"
tmp=$(mktemp -d "$RUNNER_TEMP/preview.XXXXXX")
cp export_presets.cfg "$tmp/preset"
trap 'cp "$tmp/preset" export_presets.cfg; rm -rf "$tmp"' EXIT
sed -i -e "s|^package/unique_name=.*|package/unique_name=\"$pkg\"|" \
       -e "s|^package/name=.*|package/name=\"$name\"|" export_presets.cfg
COURTVR_EXPORT="$tmp/preview.apk" bash tools/export_quest.sh
"$bt/zipalign" -P 16 -f 4 "$tmp/preview.apk" "$tmp/aligned.apk"
"$bt/aapt" dump badging "$tmp/aligned.apk" > "$tmp/info"
grep -F "package: name='$pkg' versionCode='$GITHUB_RUN_NUMBER'" "$tmp/info"
grep -F "native-code: 'arm64-v8a'" "$tmp/info"
umask 077
export PREVIEW_PASS="$(openssl rand -hex 32)"
keytool -genkeypair -keystore "$tmp/key.p12" -storetype PKCS12 -storepass:env PREVIEW_PASS \
  -alias preview -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=$name"
"$bt/apksigner" sign --ks "$tmp/key.p12" --ks-pass env:PREVIEW_PASS --ks-key-alias preview --out "$out" "$tmp/aligned.apk"
unset PREVIEW_PASS
"$bt/apksigner" verify --verbose --print-certs "$out"
"$bt/zipalign" -c -P 16 4 "$out"
echo "SideQuest: CourtVR-SideQuest-$GITHUB_RUN_NUMBER.apk · standalone preview, separate saves. No FPS update." >> "$GITHUB_STEP_SUMMARY"
