#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
AAR_FILE=$(ls "$ROOT_DIR"/app/libs/sherpa-onnx-*.aar 2>/dev/null | head -n 1 || true)
APK_FILES=(
    "$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
    "$ROOT_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"
    "$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
)

ZIPALIGN_BIN="$SDK_DIR/build-tools/36.0.0/zipalign"
if [[ ! -x "$ZIPALIGN_BIN" ]]; then
    ZIPALIGN_BIN="$(find "$SDK_DIR/build-tools" -maxdepth 2 -type f -name zipalign 2>/dev/null | sort -V | tail -n 1 || true)"
fi

if [[ -z "$AAR_FILE" || ! -f "$AAR_FILE" ]]; then
    echo "ERROR: No sherpa-onnx-*.aar found under app/libs/"
    exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

echo "=== 1. AAR Size & Native Libraries ==="
ls -lh "$AAR_FILE"
AAR_BYTES=$(stat -c "%s" "$AAR_FILE")
echo "AAR bytes: $AAR_BYTES"

unzip -q "$AAR_FILE" "jni/*/*.so" -d "$TMP_DIR/aar"
echo ""
echo "Per-ABI .so sizes:"
for abi_dir in "$TMP_DIR"/aar/jni/*; do
    abi="$(basename "$abi_dir")"
    total_abi=$(du -sb "$abi_dir" | awk '{print $1}')
    echo "  ABI $abi (total: $total_abi bytes):"
    for so in "$abi_dir"/*.so; do
        so_bytes=$(stat -c "%s" "$so")
        printf "    %-30s %10d bytes\n" "$(basename "$so")" "$so_bytes"
    done
done

echo ""
echo "=== 2. ELF PT_LOAD 16 KB (0x4000) Page Alignment Check ==="
FAIL_COUNT=0
for so in "$TMP_DIR"/aar/jni/*/*.so; do
    rel="${so#"$TMP_DIR/aar/"}"
    aligns=$(readelf -lW "$so" | awk '$1 == "LOAD" { print $NF }' | sort -u | tr '\n' ' ')
    status="OK"
    for a in $aligns; do
        if [[ "$a" != "0x4000" && "$a" != "0x10000" ]]; then
            status="FAIL ($a)"
            FAIL_COUNT=$((FAIL_COUNT + 1))
        fi
    done
    printf "  %-50s Align: %-12s [%s]\n" "$rel" "$aligns" "$status"
done

CHECKED_APK=0
for APK_FILE in "${APK_FILES[@]}"; do
    [[ -f "$APK_FILE" ]] || continue
    CHECKED_APK=$((CHECKED_APK + 1))
    APK_NAME="$(basename "$APK_FILE")"
    echo ""
    echo "=== 3. APK Verification: $APK_NAME ==="
    ls -lh "$APK_FILE"
    APK_BYTES=$(stat -c "%s" "$APK_FILE")
    echo "APK bytes: $APK_BYTES"

    APK_TMP="$TMP_DIR/apk-$CHECKED_APK"
    mkdir -p "$APK_TMP"
    unzip -q "$APK_FILE" "lib/*/*.so" -d "$APK_TMP"
    for so in "$APK_TMP"/lib/*/*.so; do
        [[ -f "$so" ]] || continue
        rel="${so#"$APK_TMP/"}"
        aligns=$(readelf -lW "$so" | awk '$1 == "LOAD" { print $NF }' | sort -u | tr '\n' ' ')
        status="OK"
        for a in $aligns; do
            if [[ "$a" != "0x4000" && "$a" != "0x10000" ]]; then
                status="FAIL ($a)"
                FAIL_COUNT=$((FAIL_COUNT + 1))
            fi
        done
        printf "  %-50s Align: %-12s [%s]\n" "$rel" "$aligns" "$status"
    done

    if [[ -n "$ZIPALIGN_BIN" && -x "$ZIPALIGN_BIN" ]]; then
        if "$ZIPALIGN_BIN" -c -P 16 4 "$APK_FILE"; then
            echo "zipalign -c -P 16 4: PASS"
        else
            echo "zipalign -c -P 16 4: FAIL"
            FAIL_COUNT=$((FAIL_COUNT + 1))
        fi
    else
        echo "zipalign not found under $SDK_DIR/build-tools (skipped)"
    fi
done

if [[ "$CHECKED_APK" -eq 0 ]]; then
    echo ""
    echo "No APK built yet; run ./gradlew :app:assembleDebug :app:assembleRelease first."
fi

if [[ "$FAIL_COUNT" -ne 0 ]]; then
    echo "FAILED with $FAIL_COUNT alignment issue(s)."
    exit 1
fi
echo ""
echo "All 16 KB page-size alignment checks PASSED."
