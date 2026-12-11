#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
javac -d "$classes" "$root/app/src/main/java/io/github/l0stbyte001/screenscope/OcrGeometry.java" "$root/app/src/main/java/io/github/l0stbyte001/screenscope/CropBox.java" "$root/tests/OcrGeometryTest.java"
java -cp "$classes" io.github.l0stbyte001.screenscope.OcrGeometryTest
