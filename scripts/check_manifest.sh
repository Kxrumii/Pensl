#!/usr/bin/env bash
# Audit merged manifest pada APK release: izin, komponen yang diekspor, dan tipe foreground service.
# Gagal bila ada izin atau komponen eksport baru yang belum masuk daftar di bawah, supaya perubahan
# izin tidak lolos tanpa disengaja (dan Data Safety/privacy policy ikut ditinjau).
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
APK_FILE="${1:-$ROOT_DIR/app/build/outputs/apk/release/app-release-unsigned.apk}"
APP_ID="app.project.kel2"

AAPT2_BIN="$(find "$SDK_DIR/build-tools" -maxdepth 2 -type f -name aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
if [[ -z "$AAPT2_BIN" ]]; then
    echo "ERROR: aapt2 tidak ditemukan di $SDK_DIR/build-tools"
    exit 1
fi
if [[ ! -f "$APK_FILE" ]]; then
    echo "ERROR: APK tidak ada: $APK_FILE (jalankan ./gradlew :app:assembleRelease dulu)"
    exit 1
fi

# Izin yang boleh ada. Yang dideklarasikan aplikasi: mikrofon, notifikasi, internet, foreground service
# (mikrofon, mediaProcessing, dataSync), dan WAKE_LOCK untuk pemrosesan Studio. Sisanya ditambahkan pustaka.
ALLOWED_PERMISSIONS=(
    android.permission.RECORD_AUDIO
    android.permission.FOREGROUND_SERVICE
    android.permission.FOREGROUND_SERVICE_MICROPHONE
    android.permission.FOREGROUND_SERVICE_MEDIA_PROCESSING  # pemrosesan Studio, Android 15+
    android.permission.FOREGROUND_SERVICE_DATA_SYNC         # pemrosesan Studio, Android 14 ke bawah
    android.permission.POST_NOTIFICATIONS
    android.permission.INTERNET
    android.permission.ACCESS_NETWORK_STATE   # media3; juga dipakai peringatan jaringan berbayar (#10)
    android.permission.WAKE_LOCK              # pemrosesan Studio dan media3 ExoPlayer
    "$APP_ID.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"  # androidx.core
)
# Komponen yang boleh diekspor (exported=true).
ALLOWED_EXPORTED=(
    id.voca.audio.MainActivity                    # launcher
    androidx.profileinstaller.ProfileInstallReceiver  # pustaka, dilindungi izin DUMP
)

FAIL=0
echo "=== Izin di merged manifest ($APK_FILE) ==="
mapfile -t ACTUAL_PERMISSIONS < <("$AAPT2_BIN" dump permissions "$APK_FILE" | sed -n "s/^uses-permission: name='\(.*\)'$/\1/p" | sort -u)
for perm in "${ACTUAL_PERMISSIONS[@]}"; do
    ok=0
    for allowed in "${ALLOWED_PERMISSIONS[@]}"; do
        [[ "$perm" == "$allowed" ]] && ok=1 && break
    done
    if [[ "$ok" -eq 1 ]]; then echo "  OK    $perm"; else echo "  BARU  $perm  <- tidak ada di daftar"; FAIL=$((FAIL + 1)); fi
done

echo ""
echo "=== Komponen exported=true ==="
MANIFEST_TREE="$("$AAPT2_BIN" dump xmltree --file AndroidManifest.xml "$APK_FILE")"
EXPORTED=$(printf '%s\n' "$MANIFEST_TREE" | python3 -c '
import re, sys
name = None
for line in sys.stdin:
    m = re.match(r"\s*E: (activity|activity-alias|service|receiver|provider)\b", line)
    if m:
        name = None
        continue
    m = re.search(r"android:name\(0x01010003\)=\"([^\"]+)\"", line)
    if m and name is None:
        name = m.group(1)
    if "android:exported(0x01010010)=true" in line and name:
        print(name)
')
for comp in $EXPORTED; do
    ok=0
    for allowed in "${ALLOWED_EXPORTED[@]}"; do
        [[ "$comp" == "$allowed" ]] && ok=1 && break
    done
    if [[ "$ok" -eq 1 ]]; then echo "  OK    $comp"; else echo "  BARU  $comp  <- tidak ada di daftar"; FAIL=$((FAIL + 1)); fi
done

echo ""
echo "=== Foreground service ==="
if printf '%s\n' "$MANIFEST_TREE" | grep -q 'foregroundServiceType(0x01010599)=0x00000080'; then
    echo "  OK    MicrophoneRecordingService bertipe microphone (0x80)"
else
    echo "  GAGAL foregroundServiceType microphone tidak ditemukan"
    FAIL=$((FAIL + 1))
fi
# mediaProcessing (0x2000) | dataSync (0x1) untuk StudioProcessingService.
if printf '%s\n' "$MANIFEST_TREE" | grep -q 'foregroundServiceType(0x01010599)=0x00002001'; then
    echo "  OK    StudioProcessingService bertipe mediaProcessing|dataSync (0x2001)"
else
    echo "  GAGAL foregroundServiceType mediaProcessing|dataSync tidak ditemukan"
    FAIL=$((FAIL + 1))
fi

if [[ "$FAIL" -ne 0 ]]; then
    echo ""
    echo "FAILED: $FAIL temuan. Bila perubahan disengaja, perbarui daftar di scripts/check_manifest.sh, Data Safety, dan privacy policy."
    exit 1
fi
echo ""
echo "Audit manifest lulus."
