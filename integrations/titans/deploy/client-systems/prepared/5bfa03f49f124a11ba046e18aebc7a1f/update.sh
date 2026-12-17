#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
test -f "$target/.adin-cosmetics-managed"
cd "$target"
(cd "$package" && sha256sum --check sources.sha256 >/dev/null)
# Validate every selected source before any backup or installation starts.
while IFS= read -r name; do test -f "$package/sources/$name"; done < "$package/replace-files.txt"
python3 - "$package" "$target" <<'PY'
import hashlib,json,stat,sys
from pathlib import Path
package,target=map(Path,sys.argv[1:]);manifest=json.loads((package/'manifest.json').read_text())
for name,digest in manifest['expected'].items():
    path=target/name
    if digest is None:
        if path.exists() or path.is_symlink():raise RuntimeError('Previously absent live file appeared: '+name)
    elif not stat.S_ISREG(path.lstat().st_mode) or hashlib.sha256(path.read_bytes()).hexdigest()!=digest:
        raise RuntimeError('Live source differs from the reviewed snapshot: '+name)
PY
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)";test -n "$container"
runtime_user="$(docker inspect --format '{{.Config.User}}' "$container")";runtime_user="${runtime_user:-0}"
image_ref="$(docker inspect --format '{{.Config.Image}}' "$container")"
image_id="$(docker inspect --format '{{.Image}}' "$container")"
backup="$(mktemp -d /root/badlion-before-client-systems-XXXXXXXX)"
backup_ref="badlion-rollback/client-systems:$(basename "$backup")"
docker image tag "$image_id" "$backup_ref"
cp "$package/manifest.json" "$backup/manifest.json"
printf '%s\n' "$image_ref" > "$backup/image-ref"
printf '%s\n' "$backup_ref" > "$backup/backup-ref"
python3 - "$package" "$target" "$backup" <<'PY'
import json,shutil,sys
from pathlib import Path
package,target,backup=map(Path,sys.argv[1:]);(backup/'sources').mkdir()
manifest=json.loads((package/'manifest.json').read_text())
for name in manifest['replace']:
    original=target/name
    if original.exists():shutil.copy2(original,backup/'sources'/name)
PY
cp "$package/rollback.sh" "$backup/rollback.sh"
rollback() { trap - ERR; bash "$backup/rollback.sh"; exit 1; }
trap rollback ERR
while IFS= read -r name; do install -m 0644 "$package/sources/$name" "$target/$name"; done < "$package/replace-files.txt"
"${compose[@]}" build cosmetics
# The tests use temporary stores and fake session verifiers, with no production data mounted.
chmod 0755 "$package" "$package/test" "$package/test/fixtures"
chmod 0644 "$package/sources/Dockerfile"
find "$package/test" -type f -exec chmod 0644 {} +
"${compose[@]}" run --rm --no-deps --user "$runtime_user" \
  --env DATA_DIR=/tmp/badlion-client-systems-tests --env STAFF_COSMETICS_DIR= \
  --env BADLION_TEST_FIXTURES=/app/test/fixtures \
  --volume "$package/test:/app/test:ro" --volume "$package/sources/Dockerfile:/app/Dockerfile:ro" \
  --volume "$package/test/fixtures:/gametest/resources:ro" --entrypoint sh cosmetics -c 'node --test --test-timeout=120000 --test-force-exit test/*.test.mjs'
"${compose[@]}" up -d --no-deps --no-build cosmetics
if test -n "$("${compose[@]}" ps -q caddy)"; then
  "${compose[@]}" exec -T caddy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile --force
fi
ready=0
for attempt in $(seq 1 25); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const root="http://127.0.0.1:8080";
    const h=await fetch(root+"/health").then(r=>r.json());
    if(h.version!==20||!["staffCosmetics","clientPolicy","supportIssues","controlAudit"].every(c=>h.capabilities.includes(c)))process.exit(1);
    for(const [route,method] of [["/v1/client-policy","GET"],["/v1/issues","GET"],["/v1/admin/client-systems","GET"],["/v1/admin/issues","GET"],["/v1/staff-cosmetics","POST"]]) {
      const r=await fetch(root+route,{method,headers:{"Content-Type":"application/json"},...(method==="POST"?{body:JSON.stringify({action:"catalog"})}:{})});
      if(r.status!==401||r.headers.get("Cache-Control")!=="no-store")process.exit(1);
    }
    const publicCatalog=await fetch(root+"/v1/catalog").then(r=>r.text());if(publicCatalog.includes("staff/"))process.exit(1);
  '; then ready=1;break;fi
  sleep 2
done
test "$ready" = 1
# Wait for the public proxy route too. No credentials enter this health probe;
# the connected workstation subsequently verifies HTTPS with its trusted CA.
public_ready=0
for attempt in $(seq 1 45); do
  if python3 - <<'PY'
import json,ssl,sys,urllib.request
try:
    with urllib.request.urlopen('https://169.58.79.130/health',context=ssl._create_unverified_context(),timeout=5) as response:
        value=json.load(response)
    sys.exit(0 if value.get('version')==20 and 'clientPolicy' in value.get('capabilities',[]) else 1)
except Exception:sys.exit(1)
PY
  then public_ready=1;break;fi
  sleep 2
done
test "$public_ready" = 1
trap - ERR
echo "READY - Cosmetics service v20. Rollback: bash $backup/rollback.sh"
