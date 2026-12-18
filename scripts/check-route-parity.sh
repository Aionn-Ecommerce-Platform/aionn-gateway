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

missing=0
for path in "${REQUIRED[@]}"; do
  if ! grep -Fq "Path=${path}" "$ROUTES"; then
    echo "MISSING route prefix: $path" >&2
    missing=1
  fi
done

if [ "$missing" -ne 0 ]; then
  exit 1
fi

echo "gateway route inventory covers all required prefixes (${#REQUIRED[@]})"
