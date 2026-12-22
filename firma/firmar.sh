#!/usr/bin/env bash
# Firma el APK con la llave privada, que vive solo en el secreto SERENO_KEY de GitHub.
# Uso: SERENO_KEY=... firma/firmar.sh sin-firmar.apk sereno.apk
#
# linaje.bin es la constancia de que la llave vieja (fue pública hasta la v6) le pasó
# el lugar a la nueva: con eso Android instala encima sin perder datos y, desde ahí,
# rechaza lo que venga firmado con la vieja. Ni linaje.bin ni firma.pem son secretos.
set -euo pipefail
umask 077
here="$(cd "$(dirname "$0")" && pwd)"
expected=e0c733a213d53067245aefceaaeb56f0986f7e91bc13e4773c0352a029f03334
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"

if [ -z "${SERENO_KEY:-}" ]; then
  echo "Falta el secreto SERENO_KEY (Settings → Secrets and variables → Actions)." >&2
  exit 1
fi

key="$(mktemp)"
trap 'rm -f "$key"' EXIT
printf %s "$SERENO_KEY" | tr -d '[:space:]' | base64 -d > "$key"

"$tools/apksigner" sign --key "$key" --cert "$here/firma.pem" --lineage "$here/linaje.bin" \
  --min-sdk-version 28 --rotation-min-sdk-version 28 \
  --v1-signing-enabled false --v2-signing-enabled false --v3-signing-enabled true \
  --v4-signing-enabled false --out "$2" "$1"

# No se publica nada que no haya quedado firmado con la llave esperada.
certs="$("$tools/apksigner" verify --min-sdk-version 28 --print-certs "$2")"
echo "$certs"
grep -q "certificate SHA-256 digest: $expected" <<< "$certs"
