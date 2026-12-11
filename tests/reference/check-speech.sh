#!/usr/bin/env bash
# Requires the AOSP frameworks/av/media/libeffects/dynamicsproc/dsp sources and Eigen 3.
set -euo pipefail
dsp=${1:?Pass the AOSP dynamicsproc/dsp directory}
eigen=${2:?Pass the Eigen 3 include directory}
root=$(cd "$(dirname "$0")/../.." && pwd)
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
mkdir -p "$scratch"/{android,log,classes}
# The reference algorithm uses Android logging. Supply those macros on the host.
touch "$scratch/android/log.h"
cat > "$scratch/log/log.h" <<'HEADER'
#pragma once
#include <cmath>
#include <cstdio>
using std::sqrt;
#define ALOGV(...) ((void)0)
#define ALOGW(...) ((void)0)
#define ALOGE(...) std::fprintf(stderr, __VA_ARGS__)
HEADER
"${CXX:-c++}" -std=c++17 -O1 -I"$scratch" -I"$dsp" -I"$eigen" \
  "$dsp/DPBase.cpp" "$dsp/DPFrequency.cpp" "$root/tests/reference/speech.cpp" -o "$scratch/speech"
javac --release 8 -d "$scratch/classes" "$root/src/dev/sovo/player/SpeechProfile.java" \
  "$root/tests/dev/sovo/player/SpeechProfileTest.java"
java -cp "$scratch/classes" dev.sovo.player.SpeechProfileTest --reference-settings | "$scratch/speech"
