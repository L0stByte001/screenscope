#!/usr/bin/env bash
# Verify the delivered build and the declared assistant security boundary.
set -euo pipefail

root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
apk=${1:-"$root/app/build/outputs/apk/debug/app-debug.apk"}
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/37.0.0"

"$tools/apksigner" verify --verbose "$apk"
"$tools/zipalign" -c -P 16 4 "$apk"
badging=$("$tools/aapt2" dump badging "$apk")
grep -q "name='io.github.l0stbyte001.screenscope'" <<<"$badging"
version_name=$(awk -F"'" '/^[[:space:]]*versionName /{print $2; exit}' "$root/app/build.gradle")
version_code=$(awk '/^[[:space:]]*versionCode /{print $2; exit}' "$root/app/build.gradle")
test -n "$version_name" && test -n "$version_code"
grep -Fq "versionCode='${version_code}' versionName='${version_name}'" <<<"$badging"
grep -q "targetSdkVersion:'37'" <<<"$badging"
grep -q "native-code: 'arm64-v8a'" <<<"$badging"
grep -q "launchable-activity: name='io.github.l0stbyte001.screenscope.SetupActivity'" <<<"$badging"

for icon in text translate search qr camera gallery; do
    "$tools/aapt2" dump xmltree "$apk" --file "res/drawable/ic_mode_${icon}.xml" | grep "E: path" >/dev/null
done
manifest=$("$tools/aapt2" dump xmltree "$apk" --file AndroidManifest.xml)
assistant=$("$tools/aapt2" dump xmltree "$apk" --file res/xml/assistant.xml)
grep -q 'android.permission.BIND_VOICE_INTERACTION' <<<"$manifest"
grep -q "android.intent.action.TTS_SERVICE" <<<"$manifest"
grep -q 'QrDecoderService' <<<"$manifest"
grep -q "SetupActivity" <<<"$manifest"
if grep -q "SearchSettingsActivity" <<<"$manifest"; then
    echo "Settings must stay on the main screen." >&2
    exit 1
fi
grep -q "LensImageProvider" <<<"$manifest"
if grep -Eq 'TemporaryCropProvider|MANAGE_DOCUMENTS|DOCUMENTS_PROVIDER' <<<"$manifest"; then
    echo "The image-search build must not expose the retired system-picker provider." >&2
    exit 1
fi
grep -q "QrSourceActivity" <<<"$manifest"
! grep -Eq "android.permission.(CAMERA|READ_MEDIA_IMAGES|READ_EXTERNAL_STORAGE)" <<<"$manifest"
grep -Eq 'isolatedProcess.*(=true|0xffffffff)' <<<"$manifest"
grep -q 'android.service.voice.VoiceInteractionService' <<<"$manifest"
grep -q 'ScopeSessions' <<<"$assistant"
scope_activity=$(grep -B 4 -A 6 'name.*screenscope.ScopeActivity' <<<"$manifest")
grep -Eq 'excludeFromRecents.*(=true|0xffffffff)' <<<"$scope_activity"
grep -Eq 'exported.*(=false|0x0)' <<<"$scope_activity"
assistant37=$("$tools/aapt2" dump xmltree "$apk" --file res/xml-v37/assistant.xml)
grep -Eq 'usesAssistData.*(=true|0xffffffff)' <<<"$assistant37"
grep -Eq 'usesAssistScreenshots.*(=true|0xffffffff)' <<<"$assistant37"
if grep -q 'usesAssistStructureScreenContent' <<<"$assistant37" || grep -q 'permission.READ_ASSIST_STRUCTURE_SCREEN_CONTENT' <<<"$manifest"; then
    echo "The screenshot feature must not request structured screen content." >&2
    exit 1
fi
grep -Eq 'supportsAssist.*(=true|0xffffffff)' <<<"$assistant"
grep -Eq 'supportsLaunchVoiceAssistFromKeyguard.*(=false|0x0)' <<<"$assistant"
! grep -Eq 'android.permission.(RECORD_AUDIO|BIND_ACCESSIBILITY_SERVICE|SYSTEM_ALERT_WINDOW)' <<<"$manifest"

python3 - "$apk" <<'PY'
import struct
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as apk:
    native = [n for n in apk.namelist() if n.startswith("lib/") and n.endswith(".so")]
    assert native and all(n.startswith("lib/arm64-v8a/") for n in native), native
    for name in native:
        elf = apk.read(name)
        assert elf[:6] == b"\x7fELF\x02\x01", name
        phoff, = struct.unpack_from("<Q", elf, 32)
        entsize, count = struct.unpack_from("<HH", elf, 54)
        for i in range(count):
            pos = phoff + entsize * i
            kind, = struct.unpack_from("<I", elf, pos)
            if kind == 1:  # PT_LOAD
                alignment, = struct.unpack_from("<Q", elf, pos + 48)
                assert alignment >= 16384, (name, alignment)
    print(f"Verified {len(native)} arm64 libraries support 16 KiB ELF alignment.")
PY
echo "APK packaging checks passed."
