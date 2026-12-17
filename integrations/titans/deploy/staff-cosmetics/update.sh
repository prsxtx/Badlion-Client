#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
cd "$target"
test -f .adin-cosmetics-managed
test ! -e staff-art
(cd "$package" && sha256sum --check sources.sha256 >/dev/null)
python3 "$package/patch_service.py" "$target" "$package/prepared"
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)"
test -n "$container"
runtime_user="$(docker inspect --format '{{.Config.User}}' "$container")"
runtime_user="${runtime_user:-0}"
backup="$(mktemp -d /root/badlion-before-staff-cosmetics-XXXXXXXX)"
image_ref="$(docker inspect --format '{{.Config.Image}}' "$container")"
image_id="$(docker inspect --format '{{.Image}}' "$container")"
backup_ref="badlion-rollback/staff-cosmetics:$(basename "$backup")"
docker image tag "$image_id" "$backup_ref"
for name in server.mjs Dockerfile; do test -f "$name" && test ! -L "$name"; cp -p "$name" "$backup/$name"; done
printf '%s\n' "$image_ref" > "$backup/image-ref"
printf '%s\n' "$backup_ref" > "$backup/backup-ref"
printf '%s\n' "$runtime_user" > "$backup/runtime-user"
cp "$package/rollback.sh" "$backup/rollback.sh"
rollback() { trap - ERR; bash "$backup/rollback.sh"; exit 1; }
trap rollback ERR
for name in server.mjs Dockerfile; do install -m 0644 "$package/prepared/$name" "$target/$name"; done
install -m 0644 "$package/package/staff-cosmetics.mjs" "$target/staff-cosmetics.mjs"
mkdir -m 0700 "$target/staff-art"
cp "$package"/staff-art/* "$target/staff-art/"
"${compose[@]}" build cosmetics
find "$package/test" -type d -exec chmod 0755 {} +
find "$package/test" -type f -exec chmod 0644 {} +
"${compose[@]}" run --rm --no-deps --user "$runtime_user" --env BADLION_TEST_FIXTURES=/app/test/fixtures --volume "$package/test:/app/test:ro" --entrypoint node cosmetics --test test/server.test.mjs test/cosmetic-activity.test.mjs
"${compose[@]}" up -d --no-deps --no-build cosmetics
ready=0
for attempt in $(seq 1 25); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const root="http://127.0.0.1:8080";
    const health=await fetch(root+"/health").then(r=>r.json());
    if(health.version!==19||!health.capabilities.includes("staffCosmetics")||!health.capabilities.includes("launcherChat"))process.exit(1);
    const denied=await fetch(root+"/v1/staff-cosmetics",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({action:"catalog"})});
    if(denied.status!==401||denied.headers.get("Cache-Control")!=="no-store")process.exit(1);
    const catalog=await fetch(root+"/v1/catalog").then(r=>r.text());
    if(catalog.includes("staff/"))process.exit(1);
  '; then ready=1; break; fi
  sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Private staff cosmetics v19. Rollback: bash $backup/rollback.sh"
