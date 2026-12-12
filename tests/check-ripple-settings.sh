#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
base="$root/app/src/main/java/io/github/l0stbyte001/screenscope"
javac -d "$classes" "$base"/{RippleTuning,ParticleGlow,ScanOrigin}.java "$root/tests/RippleProfileTest.java"
java -cp "$classes" io.github.l0stbyte001.screenscope.RippleProfileTest
grep -q 'RippleTuning.FINAL' "$base/SelectionView.java"
! grep -Eq '"Ripple"|Test full screen|RipplePreviewView' "$base/SetupActivity.java"
