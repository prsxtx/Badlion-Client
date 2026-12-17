#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
cd "$target"
test -f .adin-cosmetics-managed
test -f server.mjs && test ! -L server.mjs
(cd "$package" && sha256sum --check sources.sha256)
python3 "$package/patch_service.py" server.mjs > "$package/server.patched"
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)"
test -n "$container"
backup="$(mktemp -d /root/titans-before-hat-positions-XXXXXXXX)"
cp -p server.mjs "$backup/"
docker inspect --format '{{.Image}}' "$container" > "$backup/image-id"
docker inspect --format '{{.Config.Image}}' "$container" > "$backup/image-ref"
cp "$package/rollback.sh" "$backup/rollback.sh"
rollback() {
  trap - ERR
  bash "$backup/rollback.sh"
  exit 1
}
trap rollback ERR
staging="$(mktemp "$target/.server.mjs.XXXXXXXX")"
install -m 0644 "$package/server.patched" "$staging"
mv -f "$staging" server.mjs
"${compose[@]}" build cosmetics
find "$package/test" -type d -exec chmod 0755 {} +
find "$package/test" -type f -exec chmod 0644 {} +
"${compose[@]}" run --rm --no-deps --volume "$package/test:/app/test:ro" --entrypoint node cosmetics --test --test-name-pattern 'wardrobe v4 shares hats' test/server.test.mjs
"${compose[@]}" up -d --no-deps --no-build cosmetics
ready=0
for attempt in $(seq 1 25); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const response=await fetch("http://127.0.0.1:8080/health").then(r=>r.json());
    if(response.version!==16||!response.capabilities.includes("hatPositions"))process.exit(1);
  '; then ready=1; break; fi
  sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Badlion hat positions v16. Rollback: bash $backup/rollback.sh"
