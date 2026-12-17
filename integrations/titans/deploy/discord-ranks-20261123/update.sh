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
old_bot="$(docker inspect adin-cosmetics-rank-bot-1 --format '{{.Image}}')"
service_tag="$(docker inspect adin-cosmetics-cosmetics-1 --format '{{.Config.Image}}')"
bot_tag="$(docker inspect adin-cosmetics-rank-bot-1 --format '{{.Config.Image}}')"
backup="$package/before.tar.gz"
tar -czf "$backup" ranks.mjs discord/rank_command.py
rollback() {
  trap - ERR
  echo 'Rank update failed; restoring prior sources and container images.'
  tar -xzf "$backup" -C "$target"
  docker image tag "$old_service" "$service_tag"
  docker image tag "$old_bot" "$bot_tag"
  "${compose[@]}" up -d --no-deps --no-build cosmetics rank-bot
}
trap rollback ERR
python3 "$package/install.py" "$target" "$package" --apply
"${compose[@]}" build cosmetics rank-bot
"${compose[@]}" run --rm --no-deps --entrypoint python rank-bot -c 'from rank_command import RANKS; assert len(RANKS)==11 and RANKS["insiderplus"]=="Insider+"; print("New bot image has eleven ranks.")'
"${compose[@]}" up -d --no-build --no-deps cosmetics rank-bot
ready=0
for attempt in $(seq 1 35); do
  if "${compose[@]}" exec -T cosmetics node --input-type=module -e '
    const response=await fetch("http://127.0.0.1:8080/v1/rank-catalog");
    const ranks=(await response.json()).ranks;
    const expected=["user","insider","mod","srmod","admin","twitch","youtube","beta","vip","insiderplus","owner"];
    if(!response.ok || JSON.stringify(ranks)!==JSON.stringify(expected))process.exit(1);
    const health=await fetch("http://127.0.0.1:8080/health"); if(!health.ok)process.exit(1);
  ' 2>/dev/null && test "$(docker inspect adin-cosmetics-cosmetics-1 --format '{{.State.Health.Status}}')" = healthy && docker logs --since 3m adin-cosmetics-rank-bot-1 2>&1 | grep -q 'rank bot ready; guild command /rang registered'; then
    ready=1; break
  fi
  sleep 2
done
test "$ready" = 1
trap - ERR
echo "READY - Eleven ranks active, Discord /rang registered, Insider+ available. Backup: $backup"
