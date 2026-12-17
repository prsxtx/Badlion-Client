#!/usr/bin/env bash
set -euo pipefail
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
test -f "$target/.adin-cosmetics-managed"
python3 - "$backup" "$target" <<'PY'
import json,shutil,sys
from pathlib import Path
backup,target=map(Path,sys.argv[1:]);manifest=json.loads((backup/'manifest.json').read_text())
for name in manifest['replace']:
    destination=target/name
    if destination.parent.resolve()!=target or '/' in name or '\\' in name:raise RuntimeError('Unexpected rollback path')
    original=backup/'sources'/name
    if original.exists():shutil.copy2(original,destination)
    elif manifest['expected'].get(name) is None:destination.unlink(missing_ok=True)
PY
image_ref="$(cat "$backup/image-ref")";backup_ref="$(cat "$backup/backup-ref")"
docker image tag "$backup_ref" "$image_ref"
cd "$target"
docker compose -p adin-cosmetics --profile '*' up -d --no-deps --no-build --force-recreate cosmetics
if test -n "$(docker compose -p adin-cosmetics --profile '*' ps -q caddy)"; then
  docker compose -p adin-cosmetics --profile '*' exec -T caddy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile --force
fi
echo 'Previous service image and sources restored; persistent user data was kept.'
