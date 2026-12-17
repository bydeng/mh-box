#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BRIDGE="$ROOT/kernel/mihomo-bridge"
if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <mihomo-config.yaml> <managed-home-directory>" >&2
  exit 2
fi

cd "$BRIDGE"
go run -tags 'with_gvisor,cmfa' ./cmd/mihomo-validate "$1" "$2"
