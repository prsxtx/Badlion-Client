#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
cd "$target"
test -f .adin-cosmetics-managed
test -f catalog.json && test ! -L catalog.json
(cd "$package" && sha256sum --check sources.sha256)

python3 - "$package/additions.json" "$package/merged.json" <<'PY'
import json, re, sys
from pathlib import Path

catalog = json.loads(Path('catalog.json').read_text())
additions = json.loads(Path(sys.argv[1]).read_text())
assert isinstance(catalog['capes'], list) and 'adin' in catalog['capes']
assert additions and len(set(additions)) == len(additions)
assert all(re.fullmatch(r'collection/imported_[a-z0-9_]+', part) for part in additions)
catalog['capes'] = list(dict.fromkeys([*catalog['capes'], *additions]))
Path(sys.argv[2]).write_text(json.dumps(catalog, indent=2) + '\n')
PY

compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)"
test -n "$container"
backup="$(mktemp -d /root/badlion-before-cape-catalog-XXXXXXXX)"
image_ref="$(docker inspect --format '{{.Config.Image}}' "$container")"
image_id="$(docker inspect --format '{{.Image}}' "$container")"
backup_ref="badlion-rollback/cape-catalog:$(basename "$backup")"
docker image tag "$image_id" "$backup_ref"
cp -p -- catalog.json "$backup/catalog.json"
cp -- "$package/rollback.sh" "$backup/rollback.sh"
printf '%s\n' "$image_ref" > "$backup/image-ref"
printf '%s\n' "$backup_ref" > "$backup/backup-ref"
rollback() { trap - ERR; bash "$backup/rollback.sh"; exit 1; }
trap rollback ERR
install -m 0644 "$package/merged.json" catalog.json
"${compose[@]}" build cosmetics

export CAPE_IMPORT_IDS
CAPE_IMPORT_IDS="$(cat "$package/additions.json")"
docker run --rm -i --network none -e CAPE_IMPORT_IDS --entrypoint node "$image_ref" --input-type=module < "$package/check-capes.mjs"
"${compose[@]}" up -d --no-deps --no-build cosmetics
ready=0
for attempt in $(seq 1 25); do
  if "${compose[@]}" exec -T -e CAPE_IMPORT_IDS cosmetics node --input-type=module -e '
    const ids = JSON.parse(process.env.CAPE_IMPORT_IDS);
    const base = "http://127.0.0.1:8080";
    const health = await fetch(base + "/health").then(response => response.json());
    const { capes } = await fetch(base + "/v1/catalog").then(response => response.json());
    const active = new Set(capes);
    if (health.version < 18 || !health.capabilities.includes("cosmeticActivity") || !ids.every(id => active.has(id))) process.exit(1);
  '; then ready=1; break; fi
  sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Cape catalog online. Rollback: bash $backup/rollback.sh"
