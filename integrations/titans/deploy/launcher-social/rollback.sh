#!/usr/bin/env bash
set -euo pipefail
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
test -f "$target/.adin-cosmetics-managed"
for name in server.mjs Dockerfile package.json package-lock.json launcher-social.mjs; do
  if test -f "$backup/$name"; then cp -p "$backup/$name" "$target/$name"; fi
done
docker image tag "$(cat "$backup/backup-ref")" "$(cat "$backup/image-ref")"
cd "$target"
docker compose -p adin-cosmetics --profile '*' up -d --no-deps --no-build cosmetics
echo 'Previous service restored; existing chat data was retained.'
