#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BRIDGE="$ROOT/kernel/mihomo-bridge"
OUTPUT="${OUTPUT:-$ROOT/app/libs/mihomo-mobile.aar}"
GOMOBILE_VERSION="v0.2.0-beta.2"

command -v go >/dev/null || { echo "Go is required." >&2; exit 1; }
command -v javac >/dev/null || { echo "JDK 17 javac is required." >&2; exit 1; }
: "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME is required}"

release_info="$(bash "$ROOT/scripts/resolve-latest-mihomo.sh")"
MIHOMO_VERSION="$(sed -n 's/^MIHOMO_VERSION=//p' <<<"$release_info")"
MIHOMO_COMMIT="$(sed -n 's/^MIHOMO_COMMIT=//p' <<<"$release_info")"
if [[ -z "$MIHOMO_VERSION" ]] || [[ -z "$MIHOMO_COMMIT" ]]; then
  echo "Failed to resolve the latest official mihomo release." >&2
  exit 1
fi
echo "Latest official mihomo: $MIHOMO_VERSION ($MIHOMO_COMMIT)"

cd "$BRIDGE"
go get "github.com/metacubex/mihomo@$MIHOMO_VERSION"
module_meta="$(go mod download -json "github.com/metacubex/mihomo@$MIHOMO_VERSION")"
actual_version="$(jq -r '.Version // empty' <<<"$module_meta")"
actual_commit="$(jq -r '.Origin.Hash // empty' <<<"$module_meta")"
actual_origin="$(jq -r '.Origin.URL // empty' <<<"$module_meta")"
if [[ "$actual_version" != "$MIHOMO_VERSION" ]] ||
  [[ "$actual_origin" != "https://github.com/metacubex/mihomo" ]] ||
  [[ "$actual_commit" != "$MIHOMO_COMMIT" ]]; then
  echo "Resolved mihomo module does not match official latest release:" >&2
  echo "  expected: $MIHOMO_VERSION $MIHOMO_COMMIT https://github.com/metacubex/mihomo" >&2
  echo "  actual:   $actual_version $actual_commit $actual_origin" >&2
  exit 1
fi
go mod download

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

numeric_version="${MIHOMO_VERSION#v}"
printf '%s\n' "$numeric_version" > "$ROOT/app/libs/kernel-version.txt"
printf '%s\n' "$MIHOMO_COMMIT" > "$ROOT/app/libs/kernel-commit.txt"

if [[ -n "${GITHUB_ENV:-}" ]]; then
  printf 'MIHOMO_VERSION=%s\n' "$numeric_version" >> "$GITHUB_ENV"
  printf 'MIHOMO_COMMIT=%s\n' "$MIHOMO_COMMIT" >> "$GITHUB_ENV"
fi
