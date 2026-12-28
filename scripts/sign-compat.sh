#!/usr/bin/env bash
# Firma el APK release con v1 (JAR) y v2 para máxima compatibilidad Android 7+.
# v3 se omite deliberadamente en la edición Android 7: no aporta nada en API 24-27 y v1+v2 cubren Android 7-15.
# Uso: scripts/sign-compat.sh [apk_entrada] [apk_salida]
# Por defecto usa la clave de depuración de Android para instalación directa (sideload).
# Para una clave propia: exporta CAMPROBE_KEYSTORE, CAMPROBE_KEY_ALIAS, CAMPROBE_KEYSTORE_PASS y CAMPROBE_KEY_PASS.
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
APKSIGNER="$SDK/build-tools/35.0.0/apksigner"
if [ ! -x "$APKSIGNER" ]; then
  APKSIGNER=$(ls -1 "$SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
fi
if [ -z "${APKSIGNER:-}" ] || [ ! -x "$APKSIGNER" ]; then
  echo "No se encontró apksigner. Define ANDROID_HOME con las build-tools instaladas." >&2
  exit 1
fi

IN="${1:-app/build/outputs/apk/release/app-release.apk}"
OUT="${2:-dist/CamProbe-1.0.2.apk}"
KEYSTORE="${CAMPROBE_KEYSTORE:-$HOME/.android/debug.keystore}"
KEY_ALIAS="${CAMPROBE_KEY_ALIAS:-androiddebugkey}"
KEYSTORE_PASS="${CAMPROBE_KEYSTORE_PASS:-android}"
KEY_PASS="${CAMPROBE_KEY_PASS:-android}"

if [ ! -f "$KEYSTORE" ]; then
  echo "No existe el keystore $KEYSTORE. Ejecuta antes ./gradlew assembleDebug o define CAMPROBE_KEYSTORE." >&2
  exit 1
fi
if [ ! -f "$IN" ]; then
  echo "No existe el APK de entrada $IN. Ejecuta antes ./gradlew assembleRelease." >&2
  exit 1
fi
mkdir -p "$(dirname "$OUT")"

"$APKSIGNER" sign \
  --min-sdk-version 23 \
  --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false \
  --out "$OUT" "$IN"

echo "APK firmado: $OUT"
"$APKSIGNER" verify --verbose --min-sdk-version 23 --print-certs "$OUT" | grep -E 'Verifies|Verified using|Signer #1 certificate DN|Number of signers'
sha256sum "$OUT"
