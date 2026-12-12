#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
base="$root/app/src/main/java/io/github/l0stbyte001/screenscope"
javac -d "$classes" "$base/OverlayPalette.java" "$base/CropBox.java" "$base/OcrGeometry.java" "$base/TextBackdrop.java" "$root/tests/TextBackdropTest.java"
java -cp "$classes" io.github.l0stbyte001.screenscope.TextBackdropTest
