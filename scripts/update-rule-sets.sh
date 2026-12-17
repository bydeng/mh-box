#!/usr/bin/env bash
set -euo pipefail

# This script only refreshes from reviewed commits. Bump both constants together
# with app/.../RuleSources.kt and RULE_MAPPING.md after auditing the diff.
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET="$ROOT/app/src/main/assets/rules"
META_COMMIT="76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08"
QICHI_COMMIT="0ab739e77758cfafb8a146e7afcd99cb7e146dd7"
META_ROOT="https://raw.githubusercontent.com/MetaCubeX/meta-rules-dat/$META_COMMIT/geo"
QICHI_ROOT="https://raw.githubusercontent.com/qichiyuhub/rule/$QICHI_COMMIT/rules"
mkdir -p "$TARGET/mrs"

download() {
  local path="$1"
  local name="${path//\//-}"
  curl -fL --retry 3 -o "$TARGET/mrs/$name" "$META_ROOT/$path"
}

for path in \
  geosite/category-ads-all.mrs geosite/cn.mrs geoip/cn.mrs \
  geosite/private.mrs geosite/microsoft@cn.mrs geosite/bilibili.mrs \
  geosite/youtube.mrs geosite/geolocation-!cn.mrs \
  geosite/category-ai-!cn.mrs geosite/google.mrs geosite/github.mrs \
  geosite/onedrive.mrs geosite/microsoft.mrs geosite/telegram.mrs \
  geoip/telegram.mrs
do
  download "$path"
done

temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
for pair in "cn:fakeipfilter-cn" "!cn:fakeipfilter-!cn"; do
  suffix="${pair%%:*}"
  name="${pair##*:}"
  curl -fL --retry 3 -o "$temp/$name.json" "$QICHI_ROOT/$name.json"
  python3 - "$temp/$name.json" "$TARGET/$name.list" <<'PY'
import json
import sys

source, target = sys.argv[1:]
with open(source, encoding="utf-8") as stream:
    document = json.load(stream)
prefix = {
    "domain": "DOMAIN",
    "domain_suffix": "DOMAIN-SUFFIX",
    "domain_regex": "DOMAIN-REGEX",
}
lines = []
for rule in document.get("rules", []):
    for field in ("domain", "domain_suffix", "domain_regex"):
        for value in rule.get(field, []):
            if value:
                lines.append(f"{prefix[field]},{value},DIRECT")
with open(target, "w", encoding="utf-8", newline="\n") as stream:
    stream.write("\n".join(lines) + "\n")
PY
done

sha256sum "$TARGET"/mrs/*.mrs "$TARGET"/*.list
