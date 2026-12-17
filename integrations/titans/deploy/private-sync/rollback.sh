#!/usr/bin/env bash
set -euo pipefail
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
case "$backup" in /root/titans-before-private-sync-*) ;; *) exit 1 ;; esac
cd /opt/adin-cosmetics
test -f .adin-cosmetics-managed
cp -p -- "$backup/server.mjs" "$backup/Dockerfile" .
rm -f -- private-sync.mjs
docker tag "$(cat -- "$backup/image-id")" "$(cat -- "$backup/image-ref")"
docker compose -p adin-cosmetics --profile '*' up -d --no-deps --no-build cosmetics
echo 'Restored the previous application image and source. User data remains in the service volume.'
