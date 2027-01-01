#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
format=${1:-apk}
if [[ "$format" != apk && "$format" != aab && "$format" != commerce-test-apk ]] || (( $# > 1 )); then
  echo "Usage: bash build.sh [apk|aab|commerce-test-apk]" >&2
  exit 2
fi
sdk=${ANDROID_HOME:-"$HOME/Library/Android/sdk"}
tools="$sdk/build-tools/36.0.0"
platform="$sdk/platforms/android-36/android.jar"
link_options=(-I "$platform")
manifest=AndroidManifest.xml
mock=false
if [[ "$format" == commerce-test-apk ]]; then
  if [[ -n ${SOVO_ANDROID_KEYSTORE:-} || -n ${SOVO_ANDROID_STORE_PASS_FILE:-} ]]; then
    echo "Mock commerce APK is unsigned; do not provide the production signing key." >&2
    exit 2
  fi
  manifest=AndroidManifest.commerce-test.xml
  mock=true
  link_options+=(--custom-package dev.sovo.player)
fi
if [[ "$format" == aab ]]; then
  : "${BUNDLETOOL_JAR:?Set BUNDLETOOL_JAR to an official bundletool JAR}"
  link_options+=(--proto-format)
fi
output="$PWD/build"
mkdir -p "$output"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex" "$tmp/gen"
printf 'package dev.sovo.player; final class CommerceBuild { static final boolean MOCK = %s; }\n' "$mock" > "$tmp/CommerceBuild.java"
"$tools/aapt2" compile --dir res -o "$tmp/resources.zip"
"$tools/aapt2" link "${link_options[@]}" --manifest "$manifest" --java "$tmp/gen" \
  -o "$tmp/resources.apk" "$tmp/resources.zip"
javac --release 8 -encoding UTF-8 -classpath "$platform" -d "$tmp/classes" \
  src/dev/sovo/player/*.java "$tmp/gen/dev/sovo/player/R.java" "$tmp/CommerceBuild.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$tools/d8" --lib "$platform" --min-api 26 --output "$tmp/dex" "$tmp/classes.jar"
if [[ "$format" == aab ]]; then
  module="$tmp/base"
  mkdir -p "$module/manifest" "$module/dex"
  unzip -q "$tmp/resources.apk" -d "$module"
  mv "$module/AndroidManifest.xml" "$module/manifest/AndroidManifest.xml"
  cp "$tmp/dex/classes.dex" "$module/dex/"
  (cd "$module" && zip -qr "$tmp/base.zip" .)
  java -jar "$BUNDLETOOL_JAR" build-bundle --modules="$tmp/base.zip" --output="$tmp/sovo.aab"
  java -jar "$BUNDLETOOL_JAR" validate --bundle="$tmp/sovo.aab"
  mv "$tmp/sovo.aab" "$output/sovo-android-unsigned.aab"
  exit 0
fi
(cd "$tmp/dex" && zip -q "$tmp/resources.apk" classes.dex)
if [[ "$format" == commerce-test-apk ]]; then
  "$tools/zipalign" -f 4 "$tmp/resources.apk" "$output/sovo-android-commerce-test-unsigned.apk"
  exit 0
fi
"$tools/zipalign" -f 4 "$tmp/resources.apk" "$output/sovo-android-unsigned.apk"
if [[ -n ${SOVO_ANDROID_KEYSTORE:-} ]]; then
  : "${SOVO_ANDROID_STORE_PASS_FILE:?Set the signing password file}"
  "$tools/apksigner" sign --ks "$SOVO_ANDROID_KEYSTORE" --ks-key-alias sovo \
    --ks-pass "file:$SOVO_ANDROID_STORE_PASS_FILE" --out "$output/sovo-android.apk" "$output/sovo-android-unsigned.apk"
  "$tools/apksigner" verify "$output/sovo-android.apk"
fi
