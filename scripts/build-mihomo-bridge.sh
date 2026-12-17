#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BRIDGE="$ROOT/kernel/mihomo-bridge"
OUTPUT="${OUTPUT:-$ROOT/app/libs/mihomo-mobile.aar}"
MIHOMO_VERSION="v1.19.35"
MIHOMO_COMMIT="af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0"
GOMOBILE_VERSION="v0.2.0-beta.2"

command -v go >/dev/null || { echo "Go is required." >&2; exit 1; }
command -v javac >/dev/null || { echo "JDK 17 javac is required." >&2; exit 1; }
: "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME is required}"

cd "$BRIDGE"
go mod download
actual="$(go list -m -f '{{.Version}}' github.com/metacubex/mihomo)"
if [[ "$actual" != "$MIHOMO_VERSION" ]]; then
  echo "Expected mihomo $MIHOMO_VERSION, resolved $actual" >&2
  exit 1
fi

GOBIN="${GOBIN:-$(go env GOPATH)/bin}"
GOBIN="$GOBIN" go install "github.com/sagernet/gomobile/cmd/gomobile@$GOMOBILE_VERSION"
GOBIN="$GOBIN" go install "github.com/sagernet/gomobile/cmd/gobind@$GOMOBILE_VERSION"
export PATH="$(go env GOPATH)/bin:$PATH"

# cmfa selects the external-file-descriptor Android TUN path used by
# VpnService. with_gvisor supplies mihomo's gVisor TUN stack.
gomobile bind \
  -v \
  -o "$OUTPUT" \
  -target android/arm64 \
  -androidapi 26 \
  -javapkg io.singbox.compose \
  -libname mihomo \
  -trimpath \
  -buildvcs=false \
  -tags 'with_gvisor,cmfa' \
  -ldflags '-s -w -extldflags=-Wl,-z,max-page-size=16384' \
  ./mobile

echo "mihomo source: $MIHOMO_VERSION ($MIHOMO_COMMIT)"
echo "gomobile: $GOMOBILE_VERSION"
echo "ABI: arm64-v8a"
sha256sum "$OUTPUT"
