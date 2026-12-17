#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET="$ROOT/app/src/main/assets/geodata/GeoSite.dat"
EXPECTED="efc67820c087c8ab64add55bb659ae8dc539692f799304d817d5a2fc3298937b"
URL="https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/geosite.dat"
TEMP="$(mktemp)"
trap 'rm -f "$TEMP"' EXIT

curl -fL --retry 3 -o "$TEMP" "$URL"
ACTUAL="$(sha256sum "$TEMP" | awk '{print $1}')"
if [[ "$ACTUAL" != "$EXPECTED" ]]; then
  echo "GeoSite.dat changed upstream: expected $EXPECTED, received $ACTUAL." >&2
  echo "Review the new snapshot and update the checksum before replacing it." >&2
  exit 1
fi
mkdir -p "$(dirname "$TARGET")"
mv "$TEMP" "$TARGET"

MMDB_TARGET="$ROOT/app/src/main/assets/geodata/country.mmdb"
MMDB_EXPECTED="5f1f154a7e42033876932006ecec6439569d021de000c7e00a6d32a7b7514cd9"
MMDB_URL="https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/country.mmdb"
curl -fL --retry 3 -o "$TEMP" "$MMDB_URL"
MMDB_ACTUAL="$(sha256sum "$TEMP" | awk '{print $1}')"
if [[ "$MMDB_ACTUAL" != "$MMDB_EXPECTED" ]]; then
  echo "country.mmdb changed upstream: expected $MMDB_EXPECTED, received $MMDB_ACTUAL." >&2
  exit 1
fi
mv "$TEMP" "$MMDB_TARGET"
