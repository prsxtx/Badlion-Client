#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
cd "$target"
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)"
test -n "$container"
old_image="$(docker inspect --format '{{.Image}}' "$container")"
image_ref="$(docker inspect --format '{{.Config.Image}}' "$container")"
install_sources() {
 docker run --rm --network none --read-only --user 0 \
  -v "$target:$target" -v "$package:/package:ro" --entrypoint node "$old_image" \
  /package/install.mjs "$target" /package "$1"
}
install_sources --check
backup="/root/titans-before-free-cosmetics-$(date -u +%Y%m%d-%H%M%S)"
mkdir -m 700 "$backup"
tar -czf "$backup/source.tar.gz" -- server.mjs premium.mjs
printf '%s\n' "$old_image" > "$backup/image-id"
printf '%s\n' "$image_ref" > "$backup/image-ref"
cp -- "$package/rollback.sh" "$backup/rollback.sh"
cp -- "$package/manifest.json" "$backup/manifest.json"
rollback() {
 trap - ERR
 echo 'Free-cosmetics validation failed; restoring the prior files and image.'
 bash "$backup/rollback.sh"
}
trap rollback ERR
install_sources --apply
"${compose[@]}" build cosmetics
"${compose[@]}" run --rm --no-deps --entrypoint node cosmetics --check server.mjs
"${compose[@]}" run --rm --no-deps -T --entrypoint node cosmetics --input-type=module - < "$package/verify.mjs"
"${compose[@]}" up -d --no-build --no-deps cosmetics
ready=0
for attempt in $(seq 1 25); do
 if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
 const health=await fetch("http://127.0.0.1:8080/health").then(r=>r.json());
 if(health.version!==14||!["accountState","premium","inlineHolograms","seasonalCosmetics","community"].every(value=>health.capabilities.includes(value)))process.exit(1);
 const response=await fetch("http://127.0.0.1:8080/v1/account");if(response.status!==401)process.exit(1);
 ' 2>/dev/null; then ready=1; break; fi
 sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Free-cosmetics v14 is active. Rollback: bash $backup/rollback.sh"
