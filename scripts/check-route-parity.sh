#!/usr/bin/env bash
set -euo pipefail

ROUTES="src/main/resources/gateway-routes.yml"
REQUIRED=(
  "/api/v1/**"
  "/.well-known/ucp"
  "/ucp/v1/**"
  "/ucp/mcp"
  "/ucp/schemas/**"
  "/ucp/catalog/**"
  "/ws/chat/**"
)

has_path() {
  local value="$1"
  grep -Fq "path: \"${value}\"" "$ROUTES" || grep -Fq "path: ${value}" "$ROUTES"
}

missing=0
while IFS=$'\t' read -r base service; do
  [ "$base" = "path" ] && continue
  if ! has_path "${base}/**" && ! has_path "${base}"; then
    echo "MISSING gateway route for controller base: ${base} (expected ${service})" >&2
    missing=1
  fi
done < scripts/controller-routes.tsv

for path in "${REQUIRED[@]}"; do
  case "$path" in
    "/api/v1/**") grep -Fq "/api/v1/" "$ROUTES" || { echo "MISSING prefix coverage: $path" >&2; missing=1; } ;;
    *) has_path "$path" || { echo "MISSING route prefix: $path" >&2; missing=1; } ;;
  esac
done

if [ "$missing" -ne 0 ]; then
  exit 1
fi

echo "gateway route inventory covers all controller base paths and required prefixes"