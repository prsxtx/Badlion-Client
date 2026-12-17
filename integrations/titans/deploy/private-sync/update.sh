#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
cd "$target"
test -f .adin-cosmetics-managed
test ! -e private-sync.mjs
test ! -L private-sync.mjs
test -f server.mjs && test ! -L server.mjs || exit 1
test -f Dockerfile && test ! -L Dockerfile || exit 1
(cd "$package" && sha256sum --check sources.sha256)
actual="$(tr -d '\r' < server.mjs | sha256sum | cut -d ' ' -f 1)"
expected="$(cat -- "$package/baseline-server.mjs.sha256")"
if [[ "$actual" != "$expected" ]]; then
  echo 'The live server.mjs differs from the reviewed version. No service files were changed.'
  exit 1
fi
python3 "$package/patch_dockerfile.py" Dockerfile > "$package/Dockerfile.patched"
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" config --quiet
container="$("${compose[@]}" ps -q cosmetics)"
test -n "$container"
backup="$(mktemp -d /root/titans-before-private-sync-XXXXXXXX)"
cp -p -- server.mjs Dockerfile "$backup/"
docker inspect --format '{{.Image}}' "$container" > "$backup/image-id"
docker inspect --format '{{.Config.Image}}' "$container" > "$backup/image-ref"
cp -- "$package/rollback.sh" "$backup/rollback.sh"
rollback() {
  trap - ERR
  bash "$backup/rollback.sh"
  exit 1
}
trap rollback ERR
for file in server.mjs private-sync.mjs; do
  staging="$(mktemp "$target/.$file.XXXXXXXX")"
  install -m 0644 -- "$package/$file" "$staging"
  mv -f -- "$staging" "$file"
done
staging="$(mktemp "$target/.Dockerfile.XXXXXXXX")"
cp -p -- Dockerfile "$staging"
cat -- "$package/Dockerfile.patched" > "$staging"
mv -f -- "$staging" Dockerfile
"${compose[@]}" build cosmetics
"${compose[@]}" run --rm --no-deps --entrypoint node cosmetics --input-type=module -e 'await import("./server.mjs")'
"${compose[@]}" up -d --no-deps --no-build cosmetics
ready=0
for attempt in $(seq 1 25); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const base="http://127.0.0.1:8080";
    const health=await fetch(base+"/health").then(r=>r.json());
    if (health.version!==15 || !["accountState","freeCosmetics","cosmeticSizes","privateSync"].every(v=>health.capabilities.includes(v))) process.exit(1);
    if ((await fetch(base+"/v1/private-sync")).status!==401) process.exit(1);
  ' 2>/dev/null; then ready=1; break; fi
  sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Badlion private sync v15. Rollback: bash $backup/rollback.sh"
