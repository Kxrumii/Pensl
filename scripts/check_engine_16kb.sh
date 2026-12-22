#!/usr/bin/env bash
# Memeriksa alignment segmen LOAD pada .so mesin audio (modul :engine) untuk halaman 16 KB.
# Pemakaian: scripts/check_engine_16kb.sh <berkas .so | direktori | .aar>
# Keluar dengan kode non-nol bila .so 64-bit punya segmen LOAD beralignment di bawah 0x4000, atau tidak ada .so
# ditemukan. ELF 32-bit (armeabi-v7a) hanya dilaporkan.
set -euo pipefail

if [[ $# -ne 1 ]]; then
    echo "Pemakaian: $0 <berkas .so | direktori | .aar>" >&2
    exit 2
fi
TARGET="$1"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# llvm-readelf dari NDK (sesuai versi di engine/build.gradle.kts); cadangan: readelf sistem.
find_readelf() {
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [[ -z "$sdk" && -f "$ROOT_DIR/local.properties" ]]; then
        sdk="$(sed -n 's/^sdk.dir=//p' "$ROOT_DIR/local.properties" | head -n 1)"
    fi
    sdk="${sdk:-$HOME/Android/Sdk}"
    local ndk_ver
    ndk_ver="$(sed -n 's/.*ndkVersion = "\(.*\)".*/\1/p' "$ROOT_DIR/engine/build.gradle.kts" | head -n 1)"
    local cand="$sdk/ndk/$ndk_ver/toolchains/llvm/prebuilt"
    if [[ -n "$ndk_ver" && -d "$cand" ]]; then
        local bin
        bin="$(find "$cand" -maxdepth 3 -type f -name llvm-readelf 2>/dev/null | head -n 1 || true)"
        if [[ -n "$bin" ]]; then echo "$bin"; return; fi
    fi
    command -v readelf || true
}
READELF="$(find_readelf)"
if [[ -z "$READELF" ]]; then
    echo "ERROR: llvm-readelf/readelf tidak ditemukan" >&2
    exit 2
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

SO_LIST=()
if [[ -d "$TARGET" ]]; then
    while IFS= read -r f; do SO_LIST+=("$f"); done < <(find "$TARGET" -type f -name '*.so' | sort)
elif [[ "$TARGET" == *.aar || "$TARGET" == *.zip || "$TARGET" == *.apk ]]; then
    unzip -q "$TARGET" '*.so' -d "$TMP_DIR/x" 2>/dev/null || true
    while IFS= read -r f; do SO_LIST+=("$f"); done < <(find "$TMP_DIR/x" -type f -name '*.so' 2>/dev/null | sort)
elif [[ -f "$TARGET" ]]; then
    SO_LIST+=("$TARGET")
else
    echo "ERROR: $TARGET tidak ada" >&2
    exit 2
fi

if [[ ${#SO_LIST[@]} -eq 0 ]]; then
    echo "ERROR: tidak ada berkas .so di $TARGET" >&2
    exit 1
fi

FAIL_COUNT=0
for so in "${SO_LIST[@]}"; do
    # Kolom terakhir baris LOAD pada keluaran `-lW` adalah Align.
    aligns="$("$READELF" -lW "$so" | awk '$1 == "LOAD" { print $NF }' | sort -u | tr '\n' ' ')"
    bytes="$(stat -c '%s' "$so")"
    status="OK"
    # Syarat 16 KB hanya untuk ABI 64-bit; CPU 32-bit tidak mendukung halaman 16 KB (armeabi-v7a cukup 4 KB).
    # Berkas ELF32 tetap dilaporkan tetapi tidak membuat skrip gagal.
    is32=0
    if "$READELF" -h "$so" | grep -q 'Class:[[:space:]]*ELF32'; then is32=1; fi
    if [[ -z "${aligns// /}" ]]; then
        status="FAIL (tidak ada segmen LOAD)"
        FAIL_COUNT=$((FAIL_COUNT + 1))
    fi
    for a in $aligns; do
        if (( a < 0x4000 )); then
            if (( is32 )); then
                status="INFO (32-bit, tidak wajib)"
            else
                status="FAIL ($a)"
                FAIL_COUNT=$((FAIL_COUNT + 1))
            fi
            break
        fi
    done
    rel="${so#"$TMP_DIR/x/"}"
    printf '  %-48s %10d byte  Align: %-12s [%s]\n' "$rel" "$bytes" "$aligns" "$status"
done

if [[ "$FAIL_COUNT" -ne 0 ]]; then
    echo "GAGAL: $FAIL_COUNT berkas melanggar alignment 16 KB."
    exit 1
fi
echo "Semua ${#SO_LIST[@]} berkas .so lolos alignment 16 KB (>= 0x4000)."
