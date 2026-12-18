#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LIBS_DIR="$ROOT_DIR/app/libs"
RECO_LIBS_DIR="${RECO_LIBS_DIR:-$ROOT_DIR/../RECO/app/libs}"

mkdir -p "$LIBS_DIR"

verify_sha256() {
    local file="$1"
    local expected="$2"
    local actual
    actual="$(sha256sum "$file" | awk '{print $1}')"
    [[ "$actual" == "$expected" ]]
}

fetch_aar() {
    local filename="$1"
    local expected_sha="$2"
    shift 2
    local urls=("$@")

    local target="$LIBS_DIR/$filename"
    if [[ -f "$target" ]]; then
        if verify_sha256 "$target" "$expected_sha"; then
            echo "OK: $filename already present and SHA-256 verified."
            return 0
        fi
        echo "WARN: $filename exists but SHA-256 mismatch; re-fetching..."
        rm -f "$target"
    fi

    local local_candidate="$RECO_LIBS_DIR/$filename"
    if [[ -f "$local_candidate" ]] && verify_sha256 "$local_candidate" "$expected_sha"; then
        echo "Copying verified $filename from $local_candidate..."
        cp "$local_candidate" "$target.tmp"
        if verify_sha256 "$target.tmp" "$expected_sha"; then
            mv "$target.tmp" "$target"
            echo "OK: $filename copied and SHA-256 verified."
            return 0
        fi
        rm -f "$target.tmp"
    fi

    for url in "${urls[@]}"; do
        echo "Downloading $filename from $url..."
        rm -f "$target.tmp"
        if curl -fL --retry 3 --connect-timeout 15 -o "$target.tmp" "$url"; then
            if verify_sha256 "$target.tmp" "$expected_sha"; then
                mv "$target.tmp" "$target"
                echo "OK: $filename downloaded and SHA-256 verified."
                return 0
            fi
            echo "WARN: SHA-256 mismatch for $url"
            rm -f "$target.tmp"
        else
            echo "WARN: Download failed from $url"
            rm -f "$target.tmp"
        fi
    done

    echo "ERROR: Failed to obtain $filename with expected SHA-256 $expected_sha" >&2
    return 1
}

fetch_aar \
    "sherpa-onnx-2.0.3.aar" \
    "4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50" \
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar"

fetch_aar \
    "onnxruntime-android-1.28.2.aar" \
    "01518867f78241138b6aa25925802e843a4fa9085af8d303d49e35bbb52aff4d" \
    "https://github.com/csukuangfj/onnxruntime-libs/releases/download/v1.28.2/onnxruntime-android-1.28.2.zip"

echo "All native AARs ready in $LIBS_DIR."
