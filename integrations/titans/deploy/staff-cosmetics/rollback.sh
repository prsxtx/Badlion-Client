#!/usr/bin/env bash
set -euo pipefail
backup="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
target=/opt/adin-cosmetics
test "$(realpath "$target")" = "$target"
test -f "$target/.adin-cosmetics-managed"
cd "$target"
compose=(docker compose -p adin-cosmetics --profile '*')
"${compose[@]}" stop cosmetics
for name in server.mjs Dockerfile; do cp -p "$backup/$name" "$target/$name"; done
docker image tag "$(cat "$backup/backup-ref")" "$(cat "$backup/image-ref")"
# Older service versions do not understand the new private selection IDs.
# Remove only those choices; preserve all other current player data and ranks.
"${compose[@]}" run --rm --no-deps --user "$(cat "$backup/runtime-user")" --entrypoint node cosmetics --input-type=module -e '
  import fs from "node:fs/promises";import path from "node:path";
  const file=path.resolve(process.env.DATA_DIR??"/app/data","profiles.json");
  let raw;try{raw=JSON.parse(await fs.readFile(file,"utf8"));}catch(e){if(e.code==="ENOENT")process.exit(0);throw e;}
  if(raw.format!==1||!Array.isArray(raw.profiles))throw Error("Unexpected profile database");
  for(const profile of raw.profiles){for(const kind of ["cape","shield"])if(typeof profile[kind]==="string"&&profile[kind].startsWith("staff/"))profile[kind]=null;if(profile.sizes)for(const key of Object.keys(profile.sizes))if(key.includes(":staff/"))delete profile.sizes[key];}
  await fs.writeFile(file+".staff-rollback",JSON.stringify(raw),{mode:0o600});await fs.rename(file+".staff-rollback",file);
'
"${compose[@]}" up -d --no-deps --no-build cosmetics
if test -d "$target/staff-art" && test ! -L "$target/staff-art"; then
  mv -- "$target/staff-art" "$backup/staff-art-after-rollback"
fi
echo 'Previous cosmetic service restored; other player data preserved.'
