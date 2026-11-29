#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-"$HOME/Library/Android/sdk"}
tools="$sdk/build-tools/35.0.1"
platform="$sdk/platforms/android-35/android.jar"
output="$PWD/build"
mkdir -p "$output/gen"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex"
"$tools/aapt2" compile --dir res -o "$tmp/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml --java "$output/gen" \
  -o "$tmp/resources.apk" "$tmp/resources.zip"
javac --release 8 -encoding UTF-8 -classpath "$platform" -d "$tmp/classes" \
  src/dev/sovo/player/*.java "$output/gen/dev/sovo/player/R.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$tools/d8" --lib "$platform" --min-api 26 --output "$tmp/dex" "$tmp/classes.jar"
(cd "$tmp/dex" && zip -q "$tmp/resources.apk" classes.dex)
"$tools/zipalign" -f 4 "$tmp/resources.apk" "$output/sovo-android-unsigned.apk"
if [[ -n ${SOVO_ANDROID_KEYSTORE:-} ]]; then
  : "${SOVO_ANDROID_STORE_PASS_FILE:?Set the signing password file}"
  "$tools/apksigner" sign --ks "$SOVO_ANDROID_KEYSTORE" --ks-key-alias sovo \
    --ks-pass "file:$SOVO_ANDROID_STORE_PASS_FILE" --out "$output/sovo-android.apk" "$output/sovo-android-unsigned.apk"
  "$tools/apksigner" verify "$output/sovo-android.apk"
fi
