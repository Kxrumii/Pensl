#!/usr/bin/env bash
# Mengukur ukuran .aab dan perkiraan ukuran unduhan per ABI dengan bundletool.
# Pakai: BUNDLETOOL_JAR=/jalur/bundletool.jar ./scripts/measure_aab_size.sh [jalur/ke/app-release.aab]
# bundletool diunduh dari https://github.com/google/bundletool/releases (tidak ikut repo).
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
AAB_FILE="${1:-$ROOT_DIR/app/build/outputs/bundle/release/app-release.aab}"
JAR="${BUNDLETOOL_JAR:-}"

if [[ -z "$JAR" || ! -f "$JAR" ]]; then
    echo "ERROR: set BUNDLETOOL_JAR ke bundletool-all-*.jar"
    exit 1
fi
if [[ ! -f "$AAB_FILE" ]]; then
    echo "ERROR: AAB tidak ada: $AAB_FILE (jalankan ./gradlew :app:bundleRelease dulu)"
    exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

echo "AAB: $AAB_FILE ($(stat -c %s "$AAB_FILE") byte)"
# Tanpa --ks, bundletool memakai keystore debug; cukup untuk mengukur ukuran.
java -jar "$JAR" build-apks --bundle="$AAB_FILE" --output="$TMP_DIR/app.apks" >/dev/null 2>&1

echo ""
echo "Perkiraan ukuran unduhan per ABI (byte, terkompresi seperti yang diunduh dari Play):"
for abi in arm64-v8a armeabi-v7a x86_64 x86; do
    cat > "$TMP_DIR/spec.json" <<SPEC
{"supportedAbis":["$abi"],"supportedLocales":["en","in"],"deviceFeatures":[],"glExtensions":[],"screenDensity":420,"sdkVersion":34}
SPEC
    size=$(java -jar "$JAR" get-size total --apks="$TMP_DIR/app.apks" --device-spec="$TMP_DIR/spec.json" 2>/dev/null | tail -n 1 | cut -d, -f2)
    printf "  %-12s %12s\n" "$abi" "$size"
done
