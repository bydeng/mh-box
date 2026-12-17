#!/usr/bin/env bash
set -euo pipefail

api_get() {
  local endpoint="$1"
  if command -v gh >/dev/null 2>&1; then
    gh api "$endpoint"
    return
  fi

  command -v curl >/dev/null 2>&1 || {
    echo "gh or curl is required to query official mihomo releases." >&2
    exit 1
  }
  command -v jq >/dev/null 2>&1 || {
    echo "jq is required when gh is unavailable." >&2
    exit 1
  }

  local auth=()
  if [[ -n "${GH_TOKEN:-}" ]]; then
    auth=(-H "Authorization: Bearer $GH_TOKEN")
  fi
  curl --fail --silent --show-error \
    -H "Accept: application/vnd.github+json" \
    -H "X-GitHub-Api-Version: 2022-11-28" \
    "${auth[@]}" \
    "https://api.github.com/$endpoint"
}

command -v jq >/dev/null 2>&1 || {
  echo "jq is required to parse the official mihomo release." >&2
  exit 1
}

release="$(api_get repos/MetaCubeX/mihomo/releases/latest)"
if [[ "$(jq -r '.draft // false' <<<"$release")" == "true" ]] ||
  [[ "$(jq -r '.prerelease // false' <<<"$release")" == "true" ]]; then
  echo "Official mihomo latest release is unexpectedly draft/prerelease." >&2
  exit 1
fi

tag="$(jq -r '.tag_name // empty' <<<"$release")"
if [[ ! "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Official mihomo release tag is not a stable semantic version: $tag" >&2
  exit 1
fi

ref="$(api_get "repos/MetaCubeX/mihomo/git/ref/tags/$tag")"
object_type="$(jq -r '.object.type // empty' <<<"$ref")"
commit="$(jq -r '.object.sha // empty' <<<"$ref")"

# Annotated release tags point at a tag object that must be dereferenced to
# the exact source commit used by Go.
for _ in 1 2 3; do
  [[ "$object_type" == "tag" ]] || break
  annotated="$(api_get "repos/MetaCubeX/mihomo/git/tags/$commit")"
  object_type="$(jq -r '.object.type // empty' <<<"$annotated")"
  commit="$(jq -r '.object.sha // empty' <<<"$annotated")"
done

if [[ "$object_type" != "commit" ]] || [[ ! "$commit" =~ ^[0-9a-f]{40}$ ]]; then
  echo "Could not resolve official mihomo $tag to a source commit." >&2
  exit 1
fi

printf 'MIHOMO_VERSION=%s\n' "$tag"
printf 'MIHOMO_COMMIT=%s\n' "$commit"
