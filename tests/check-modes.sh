#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cache="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/com.google.zxing/core/3.5.4"
jar=${1:-$(find "$cache" -name 'core-3.5.4.jar' -print -quit)}
test -f "$jar"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
base="$root/app/src/main/java/io/github/l0stbyte001/screenscope"
javac -cp "$jar" -d "$classes" "$base/TextRange.java" "$base/OneTimeResume.java" "$base/TextFind.java" "$base/TextIntel.java" "$base/OneTimeResume.java" "$base/CropBox.java" "$base/QrPayload.java" "$base/QrImageDecoder.java" "$base/SearchEngine.java" "$base/LensWebFlow.java" "$base/LensLinkRedirect.java" "$base/LensPageStyle.java" "$root/tests/ModesTest.java"
java -cp "$classes:$jar" io.github.l0stbyte001.screenscope.ModesTest
