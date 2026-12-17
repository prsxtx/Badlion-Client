#!/usr/bin/env bash
set -euo pipefail
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
test -f "$target/.adin-cosmetics-managed"
cp -p -- "$backup/catalog.json" "$target/catalog.json"
docker image tag "$(cat "$backup/backup-ref")" "$(cat "$backup/image-ref")"
cd "$target"
docker compose -p adin-cosmetics --profile '*' up -d --no-deps --no-build cosmetics
echo "Previous cosmetics catalog restored."
