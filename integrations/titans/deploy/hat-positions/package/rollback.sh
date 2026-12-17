#!/usr/bin/env bash
set -euo pipefail
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
case "$backup" in /root/titans-before-hat-positions-*) ;; *) exit 1 ;; esac
cd /opt/adin-cosmetics
test -f .adin-cosmetics-managed
cp -p "$backup/server.mjs" server.mjs
if docker image inspect "$(cat "$backup/image-id")" >/dev/null 2>&1; then
  docker tag "$(cat "$backup/image-id")" "$(cat "$backup/image-ref")"
else
  docker compose -p adin-cosmetics --profile '*' build cosmetics
fi
docker compose -p adin-cosmetics --profile '*' up -d --no-deps --no-build cosmetics
