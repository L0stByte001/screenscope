#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
base="$root/app/src/main/java/io/github/l0stbyte001/screenscope"
javac -d "$classes" "$base/LanguageChoices.java" "$root/tests/LanguageChoicesTest.java"
java -cp "$classes" io.github.l0stbyte001.screenscope.LanguageChoicesTest
