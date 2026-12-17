#!/usr/bin/env bash
set -euo pipefail
umask 077
package="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
cd "$target"
compose=(docker compose -p adin-cosmetics --profile '*')
python3 "$package/install.py" "$target" "$package"
"${compose[@]}" config --quiet
old_service="$(docker inspect adin-cosmetics-cosmetics-1 --format '{{.Image}}')"
service_tag="$(docker inspect adin-cosmetics-cosmetics-1 --format '{{.Config.Image}}')"
backup="$package/before.tar.gz"
tar -czf "$backup" ranks.mjs premium.mjs holograms.mjs staff-cosmetics.mjs
printf '%s\n' "$old_service" > "$package/prior-image.txt"
rollback() {
  trap - ERR
  echo 'Role update failed; restoring the previous sources and service image.'
  tar -xzf "$backup" -C "$target"
  docker image tag "$old_service" "$service_tag"
  "${compose[@]}" up -d --no-deps --no-build cosmetics
}
trap rollback ERR
python3 "$package/install.py" "$target" "$package" --apply
"${compose[@]}" build cosmetics
"${compose[@]}" run --rm -T --no-deps --entrypoint node cosmetics --input-type=module < "$package/candidate-test.mjs"
"${compose[@]}" up -d --no-build --no-deps cosmetics
ready=0
for attempt in $(seq 1 35); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const response=await fetch("http://127.0.0.1:8080/v1/rank-catalog");
    const ranks=(await response.json()).ranks;
    if(!response.ok || ranks.length!==11 || !ranks.includes("owner"))process.exit(1);
    const health=await fetch("http://127.0.0.1:8080/health"); if(!health.ok)process.exit(1);
  ' 2>/dev/null && test "$(docker inspect adin-cosmetics-cosmetics-1 --format '{{.State.Health.Status}}')" = healthy; then
    ready=1; break
  fi
  sleep 2
done
test "$ready" = 1
"${compose[@]}" exec -T cosmetics node --input-type=module < "$package/candidate-test.mjs"
trap - ERR
echo "READY - Owner inherits Admin permissions; eleven roles verified. Backup: $backup"
