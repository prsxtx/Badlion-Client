#!/usr/bin/env bash
set -euo pipefail
umask 077
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
case "$backup" in /root/titans-before-free-cosmetics-*) ;; *) echo 'Unexpected backup directory'; exit 1;; esac
test -f "$backup/source.tar.gz"
test -f /opt/adin-cosmetics/.adin-cosmetics-managed
python3 - "$backup/manifest.json" <<'PY'
import hashlib,json,sys
from pathlib import Path
manifest=json.loads(Path(sys.argv[1]).read_text())
for name in ['server.mjs','premium.mjs']:
 current=(Path('/opt/adin-cosmetics')/name).read_bytes().replace(b'\r\n',b'\n')
 if hashlib.sha256(current).hexdigest() not in manifest['files'][name].values():
  raise SystemExit('Service source changed after this update; review before rollback.')
PY
tar -xzf "$backup/source.tar.gz" -C /opt/adin-cosmetics -- server.mjs premium.mjs
old_image="$(cat -- "$backup/image-id")"
image_ref="$(cat -- "$backup/image-ref")"
cd /opt/adin-cosmetics
if docker image inspect "$old_image" >/dev/null 2>&1; then
 docker tag "$old_image" "$image_ref"
else
 docker compose -p adin-cosmetics --profile '*' build cosmetics
fi
docker compose -p adin-cosmetics --profile '*' up -d --no-build --no-deps cosmetics
echo 'Prior service sources and image restored. Persistent user data and bot configuration preserved.'
