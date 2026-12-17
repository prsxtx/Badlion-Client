"""Publish the tested Minecraft 26.2 server pack fix on the existing mod channel."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import subprocess
import sys
from uuid import uuid4
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT.parent / "docs/titans-port"
PARENT = Path("D:/Badlion-Builds/0.1.57")
BASE = PARENT / "release-53"
RELEASE = PARENT / "release-54"
PUBLIC = RELEASE / "public"
PROOF = ROOT / "build/server-pack-font-compat"
INDEX = "modrinth.index.json"
MOD_ID = "badlion-server-pack-font-fix"
KEYS = Path(os.environ["LOCALAPPDATA"]) / "BadlionRelease/TitansVServer/keys"
IDENTITY = Path.home() / ".ssh/badlion-release/badlion_release_ed25519"
sys.path.insert(0, str(ROOT.parent / "branding/vserver"))
import publish


def load(file):
    return json.loads(file.read_bytes())


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def catalog(envelope):
    return json.loads(json.loads(envelope)["payload"])


def write_receipt(path, data):
    temporary = path.with_suffix(".tmp")
    temporary.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    temporary.replace(path)


def tested_artifact():
    original = load(BASE / "published.json")
    proof = PROOF if (PROOF / "artifact.json").exists() else RELEASE / "test-evidence"
    start = load(proof / "baseline.json")
    finish = load(proof / "verified.json")
    record = load(proof / "artifact.json")
    jar = Path(record["jar"])
    if not jar.is_file():
        jar = PUBLIC / "files" / record["sha256"] / jar.name
    tested_client = next(row for row in load(DOCS / "artifacts-latest.json")["versions"] if row["minecraft"] == "26.2")
    assert original["published"] and original["revision"] == 53
    assert start["reproduced"] and finish["passed"] and finish["minecraft"] == record["minecraft"] == "26.2"
    assert start["clientSha256"] == finish["clientSha256"] == tested_client["sha256"]
    assert finish["fixSha256"] == record["sha256"] == publish.digest_file(jar)
    return original, jar, record["sha256"]


def write_sources(jar):
    target = PUBLIC / "sources" / (jar.stem + "-sources.zip")
    target.parent.mkdir(parents=True, exist_ok=True)
    source = ROOT / "patches/server-pack-font-compat/SkipFailedGlyphProvider.java"
    with ZipFile(jar) as binary, ZipFile(target, "w") as archive:
        files = {
            "LICENSE": (ROOT.parent / "LICENSE").read_bytes(),
            "src/org/badlion/compat/serverpack/SkipFailedGlyphProvider.java": source.read_bytes(),
            "resources/fabric.mod.json": binary.read("fabric.mod.json"),
            "resources/" + MOD_ID + ".mixins.json": binary.read(MOD_ID + ".mixins.json"),
            "BUILDING.md": (
                "# Badlion 26.2 server resource pack fix\n\n"
                "Use JDK 25. Set the compilation classpath to the Minecraft 26.2 client JAR "
                "and the Fabric Loader Sponge Mixin dependency. Compile the Java source with "
                "`javac --release 17 -proc:none -cp <classpath> -d classes "
                "src/org/badlion/compat/serverpack/SkipFailedGlyphProvider.java`. Place the two "
                "JSON resources at the JAR root and the compiled class under `org/badlion/compat/serverpack`.\n"
            ).encode(),
        }
        for name, data in files.items():
            archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    return target


def prepare(jar):
    packs = RELEASE / "packs"
    packs.mkdir(parents=True, exist_ok=True)
    key_copy = RELEASE / "keys"
    key_copy.mkdir(exist_ok=True)
    shutil.copyfile(KEYS / "mods-public.txt", key_copy / "mods-public.txt")
    update = ROOT / "tools/badlion-update.mjs"
    envelope = PUBLIC / "mods.json"
    if not envelope.exists():
        for original in sorted((BASE / "packs").glob("*.mrpack")):
            target = packs / original.name
            shutil.copyfile(original, target)
            with ZipFile(original) as before:
                minecraft = json.loads(before.read(INDEX))["dependencies"]["minecraft"]
            if minecraft == "26.2":
                subprocess.run(["node", str(update), "put-mod", str(target), MOD_ID, str(jar),
                                publish.HTTPS + "/badlion/", str(PUBLIC)], check=True)
        subprocess.run(["node", str(update), "mods", str(packs), "54",
                        str(KEYS / "mods-private.pem"), str(PUBLIC)], check=True)
    return write_sources(jar)


def check_scope(before, after, jar, digest):
    old, new = catalog(before), catalog(after)
    assert new["channel"] == old["channel"] == "badlion-mods-v1" and new["revision"] == 54
    assert len(new["bundles"]) == len(old["bundles"]) == 31
    changed = {}
    for previous, entry in zip(old["bundles"], new["bundles"], strict=True):
        if previous["minecraft"] != "26.2":
            assert entry == previous
            continue
        assert entry["minecraft"] == "26.2" and entry["id"] == previous["id"]
        with ZipFile(BASE / f"public/bundles/{previous['sha256']}.mrpack") as a, \
                ZipFile(PUBLIC / f"bundles/{entry['sha256']}.mrpack") as b:
            assert sorted(a.namelist()) == sorted(b.namelist())
            assert all(a.read(name) == b.read(name) for name in a.namelist() if name != INDEX)
            prior, updated = json.loads(a.read(INDEX)), json.loads(b.read(INDEX))
            assert updated["files"].pop() == {
                "id": MOD_ID, "path": "mods/" + jar.name, "enabled": True,
                "downloads": [f"{publish.HTTPS}/badlion/files/{digest}/{jar.name}"],
                "hashes": {name: hashlib.new(name, jar.read_bytes()).hexdigest() for name in ("sha1", "sha512")},
                "fileSize": jar.stat().st_size,
            }
            assert updated == prior
        changed[entry["id"]] = entry["sha256"]
    assert len(changed) == 5
    return changed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--publish", action="store_true", help="Activate the verified revision after upload")
    args = parser.parse_args()
    original, jar, digest = tested_artifact()
    before = (BASE / "public/mods.json").read_bytes()
    assert sha256(before) == original["catalogSha256"]
    active = publish.read_active("mods.json")
    assert active == before or (PUBLIC / "mods.json").is_file() and active == (PUBLIC / "mods.json").read_bytes()
    rollback = publish.read_active("rollback.json")
    assert sha256(rollback) == original["rollbackSha256"]
    sources = prepare(jar)
    after, assets = publish.mod_assets(PUBLIC, active)
    changed = check_scope(before, after, jar, digest)
    relative_sources = PurePosixPath(sources.relative_to(PUBLIC).as_posix())
    assets.append((relative_sources, sources, publish.digest_file(sources)))
    new_assets = set(changed.values()) | {digest, assets[-1][2]}
    assert len(assets) == 33 and sum(checksum in new_assets for _, _, checksum in assets) == 7
    print("Revision 54 validated locally: five 26.2 bundles and the exact tested hotfix", flush=True)
    if not args.publish:
        return

    with publish.upload_connection(IDENTITY) as client, client.open_sftp() as sftp:
        for relative, local, checksum in assets:
            if checksum in new_assets:
                publish.upload_asset(sftp, relative, local, checksum)
        with ThreadPoolExecutor(max_workers=8) as pool:
            checks = [pool.submit(publish.verify_https, relative, checksum) for relative, _, checksum in assets]
            for result in checks:
                result.result()
        if publish.read_active("rollback.json") != rollback or publish.read_active("mods.json") != active:
            raise RuntimeError("The public release changed while revision 54 was staged")
        if after != active:
            temporary = "/public/.mods.json.upload-" + uuid4().hex
            try:
                with sftp.open(temporary, "x+b") as target:
                    target.write(after)
                sftp.chmod(temporary, 0o644)
                sftp.posix_rename(temporary, "/public/mods.json")
            finally:
                try:
                    sftp.remove(temporary)
                except FileNotFoundError:
                    pass

    assert publish.read_active("mods.json") == after
    write_receipt(RELEASE / "published.json", {
        "published": True, "signatureVerified": True, "clientVersion": "0.1.57",
        "revision": 54, "baselineRevision": 53, "minecraft": "26.2",
        "verifiedAt": datetime.now().astimezone().isoformat(),
        "catalogSha256": sha256(after), "rollbackSha256": sha256(rollback),
        "changedBundles": changed, "hotfixSha256": digest,
        "assets": [{"path": relative.as_posix(), "sha256": checksum, "fullHttpsVerified": True}
                   for relative, _, checksum in assets],
    })
    print("Revision 54 active. Catalog and 33 assets verified over HTTPS.", flush=True)


if __name__ == "__main__":
    main()
