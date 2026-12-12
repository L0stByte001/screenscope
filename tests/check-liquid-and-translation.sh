#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
base="$root/app/src/main/java/io/github/l0stbyte001/screenscope"
javac -d "$classes" "$base/RadialRipple.java" "$base/RippleRefraction.java" "$base/ParticleFlow.java" "$base/ParticleGlow.java" "$base/RippleTuning.java" "$base/RippleGlintMotion.java" "$base/TranslationFit.java" "$base/OcrGeometry.java" "$base/CropBox.java" "$root/tests/LiquidAndTranslationTest.java"
java -cp "$classes" io.github.l0stbyte001.screenscope.LiquidAndTranslationTest
