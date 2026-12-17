#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
cd "$target"
test -f .adin-cosmetics-managed
(cd "$package" && sha256sum --check sources.sha256)
python3 "$package/patch_service.py" "$target" "$package/prepared"
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)"
test -n "$container"
runtime_user="$(docker inspect --format '{{.Config.User}}' "$container")"
runtime_user="${runtime_user:-0}"
backup="$(mktemp -d /root/badlion-before-launcher-chat-XXXXXXXX)"
image_ref="$(docker inspect --format '{{.Config.Image}}' "$container")"
image_id="$(docker inspect --format '{{.Image}}' "$container")"
backup_ref="badlion-rollback/launcher-chat:$(basename "$backup")"
docker image tag "$image_id" "$backup_ref"
for name in server.mjs Dockerfile package.json package-lock.json launcher-social.mjs; do
  if test -e "$name"; then test -f "$name" && test ! -L "$name"; cp -p "$name" "$backup/$name"; fi
done
printf '%s\n' "$image_ref" > "$backup/image-ref"
printf '%s\n' "$backup_ref" > "$backup/backup-ref"
cp "$package/rollback.sh" "$backup/rollback.sh"
rollback() { trap - ERR; bash "$backup/rollback.sh"; exit 1; }
trap rollback ERR
for name in server.mjs Dockerfile package.json package-lock.json; do install -m 0644 "$package/prepared/$name" "$target/$name"; done
install -m 0644 "$package/package/launcher-social.mjs" "$target/launcher-social.mjs"
"${compose[@]}" build cosmetics
find "$package/test" -type d -exec chmod 0755 {} +
find "$package/test" -type f -exec chmod 0644 {} +
"${compose[@]}" run --rm --no-deps --user "$runtime_user" --volume "$package/test:/app/test:ro" --entrypoint node cosmetics --test test/launcher-social.test.mjs
"${compose[@]}" run --rm --no-deps --user "$runtime_user" --volume "$package/test:/app/test:ro" --entrypoint node cosmetics --test --test-name-pattern 'private sync|wardrobe v4|two independent Minecraft' test/server.test.mjs
"${compose[@]}" up -d --no-deps --no-build cosmetics
ready=0
for attempt in $(seq 1 25); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const root="http://127.0.0.1:8080";
    const health=await fetch(root+"/health").then(r=>r.json());
    if(health.version!==17||!health.capabilities.includes("launcherChat")||!health.capabilities.includes("privateSync")||!health.capabilities.includes("hatPositions"))process.exit(1);
    if((await fetch(root+"/groups")).status!==401)process.exit(1);
  '; then ready=1; break; fi
  sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Badlion launcher chat v17. Rollback: bash $backup/rollback.sh"
