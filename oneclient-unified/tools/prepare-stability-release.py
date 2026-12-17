"""Prepare the reviewed 0.1.57 client, bundles, deltas and corresponding sources."""
import copy
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
WORKSPACE = ROOT.parent
DOCS = WORKSPACE / "docs/titans-port"
QA = ROOT / "build/stability-57"
OLD, NEW = Path("D:/Badlion-Builds/0.1.56"), Path("D:/Badlion-Builds/0.1.57")
RELEASE = NEW / "release-53"
PUBLIC = RELEASE / "public"
INDEX = "modrinth.index.json"
ORIGIN = "https://169.58.79.130/badlion/"
sys.path.insert(0, str(ROOT / "tools"))
delta_path = ROOT / "tools/build-client-delta.py"
import importlib.util
spec = importlib.util.spec_from_file_location("client_delta", delta_path)
delta = importlib.util.module_from_spec(spec)
spec.loader.exec_module(delta)


def load(file):
    return json.loads(file.read_text(encoding="utf-8-sig"))


def sha(file, algorithm="sha256"):
    with file.open("rb") as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def dump(file, data):
    file.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def update_source_archive(previous, artifact):
    polyplus = "oneclient-unified/modules/PolyPlus/src/main/"
    paths = [
        polyplus + "kotlin/org/polyfrost/polyplus/client/gui/OverlayScreen.kt",
        polyplus + "kotlin/org/polyfrost/polyplus/client/network/http/PolyAuthorization.kt",
        polyplus + "java/org/polyfrost/polyplus/client/network/http/SessionProofBackoff.java",
        polyplus + "kotlin/org/polyfrost/polyplus/client/social/ChatIdentity.kt",
        polyplus + "kotlin/org/polyfrost/polyplus/client/titans/TitansService.kt",
        "mod-sources/mods/Polydium/src/main/java/org/polyfrost/polydium/client/perf/SpirvCache.java",
        "oneclient-unified/tools/build-expansion-candidate.py",
        "oneclient-unified/tools/build-shader-cache.mjs",
        "oneclient-unified/test/fixtures/stability/ShaderCacheTest.java",
        "oneclient-unified/test/fixtures/stability/SessionProofBackoffTest.java"
    ]
    changed = {name:(WORKSPACE / name).read_bytes() for name in paths}
    changed["BASELINE-ARTIFACTS-0.1.56.json"] = (DOCS / "artifacts-latest.json").read_bytes()
    changed["BUILDING-STABILITY.md"] = (
        "# Building the 0.1.57 stability update\n\n"
        "Use the client source build described in BUILDING.md. Build PolyPlus for all seven targets. "
        "The stability builder takes the exact 0.1.56 JARs listed in BASELINE-ARTIFACTS-0.1.56.json "
        "and replaces the classes affected by this update. For 26.2 and 26.3, the shader build also "
        "compiles SpirvCache against the corresponding game libraries and checks concurrent writes.\n\n"
        "Within oneclient-unified, run `node tools/build.mjs --module=PolyPlus --offline`, then "
        "`node tools/build-shader-cache.mjs`, and run `tools/build-expansion-candidate.py` with "
        "`--version 0.1.57 --minecraft <version> --baseline <baseline receipt>` once per version.\n"
    ).encode()
    with zipfile.ZipFile(previous) as old, previous.open("rb") as raw:
        manifest_path = "SOURCE-MANIFEST.json"
        manifest = json.loads(old.read(manifest_path))
        assert manifest["clientVersion"] == "0.1.56"
        records = {row["path"]:row for row in manifest["files"]}
        for name, data in changed.items():
            records[name] = dict(path=name, size=len(data), sha256=hashlib.sha256(data).hexdigest())
        manifest.update(clientVersion="0.1.57", files=[records[name] for name in sorted(records)])
        changed[manifest_path] = json.dumps(manifest, indent=2).encode()
        with zipfile.ZipFile(artifact, "w", zipfile.ZIP_DEFLATED) as out:
            infos = old.infolist()
            for index, info in enumerate(infos):
                if info.filename in changed:
                    out.writestr(copy.copy(info), changed[info.filename])
                    continue
                entry = copy.copy(info)
                entry.header_offset = out.fp.tell()
                end = infos[index+1].header_offset if index+1 < len(infos) else old.start_dir
                raw.seek(info.header_offset)
                size = end - info.header_offset
                while size:
                    block = raw.read(min(size, 4 * 1024 * 1024))
                    assert block
                    out.fp.write(block)
                    size -= len(block)
                out.filelist.append(entry)
                out.NameToInfo[entry.filename] = entry
                out.start_dir = out.fp.tell()
            for name in sorted(changed.keys() - old.NameToInfo.keys()):
                out.writestr(name, changed[name])
    with zipfile.ZipFile(artifact) as verified:
        assert verified.testzip() is None
        assert len(verified.NameToInfo) == len(verified.infolist())
        for name, data in changed.items():
            assert verified.read(name) == data
        for name, record in records.items():
            assert verified.getinfo(name).file_size == record["size"]
    return dict(artifact=str(artifact), files=len(records), size=artifact.stat().st_size, sha256=sha(artifact),
                url=ORIGIN + "sources/" + artifact.name, changedEntries=sorted(changed))


def prepare():
    baseline = load(DOCS / "artifacts-latest.json")
    previous_receipt = load(DOCS / "client-0.1.56-release.json")
    assert baseline["buildVersion"] == "0.1.56" and previous_receipt["revision"] == 52 and previous_receipt["published"]
    assert sha(OLD / "public/mods.json") == previous_receipt["catalogSha256"]
    rows = load(QA / "artifacts.json")
    proof = {row["minecraft"]:row for row in load(QA / "verification.json")["versions"]}
    fwm = load(ROOT / "build/fwm-26.2/fwm-menu-1797116064323-OxvJfv.json")
    assert fwm["passed"] and fwm["modMenu"] and fwm["sha256"] == proof["26.2"]["sha256"]
    assert len(rows) == len(proof) == 7 and {row["minecraft"] for row in rows} == proof.keys()
    RELEASE.mkdir(parents=True, exist_ok=True)
    baselines = {row["minecraft"]:row for row in baseline["versions"]}
    builds = {}
    delta_assets = []
    for row in rows:
        mc = row["minecraft"]
        tested, prior = proof[mc], baselines[mc]
        artifact = Path(row["artifact"])
        assert tested["worldLoaded"] and tested["crcVerified"] and tested["localCosmeticsAndOfflineChat"]
        assert row["version"] == "0.1.57" and row["nativeBytesPreserved"]
        assert row["baselineSha256"] == prior["sha256"] and row["sha256"] == tested["sha256"] == sha(artifact)
        name = f"Badlion-Client-{mc}-{prior['loader']}-0.1.57.jar"
        assert artifact.name == name
        with zipfile.ZipFile(artifact) as jar:
            metadata = json.loads(jar.read("fabric.mod.json"))
            assert metadata["id"] == "oneclient_unified"
            assert metadata["custom"]["oneclient-unified"]["buildVersion"] == "0.1.57"
        relative = Path("files") / row["sha256"] / name
        target = PUBLIC / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.exists():
            assert os.path.samefile(artifact, target) or sha(target) == row["sha256"]
        else:
            os.link(artifact, target)
        plan = delta.build_plan(Path(prior["artifact"]), artifact)
        delta.verify_plan(plan, Path(prior["artifact"]), artifact)
        assert plan["sourceSha256"] == prior["sha256"] and plan["targetSha256"] == row["sha256"]
        patch = target.with_name(name + ".delta.json")
        raw = json.dumps(plan, separators=(",", ":")).encode() + b"\n"
        assert len(raw) <= 8 * 1024 * 1024 and len(plan["operations"]) <= 65536
        patch.write_bytes(raw)
        delta_assets.append(dict(path=patch.relative_to(PUBLIC).as_posix(), sha256=sha(patch)))
        builds[mc] = dict(id="badlion-client", path="mods/" + name,
                          hashes=dict(sha1=plan["targetSha1"], sha512=sha(artifact, "sha512")),
                          downloads=[ORIGIN + relative.as_posix()], fileSize=artifact.stat().st_size)
        print(f"{mc}: verified client and byte-exact launcher delta", flush=True)

    packs = RELEASE / "packs"
    packs.mkdir(exist_ok=True)
    files = sorted((OLD / "packs").glob("*.mrpack"))
    assert len(files) == 31
    for original in files:
        target = packs / original.name
        with zipfile.ZipFile(original) as before, zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as after:
            manifest = json.loads(before.read(INDEX))
            mc = manifest["dependencies"]["minecraft"]
            matching = [entry for entry in manifest["files"] if entry.get("id") == "badlion-client"]
            assert len(matching) == 1 and matching[0]["hashes"]["sha1"] == baselines[mc]["sha1"]
            matching[0].update(builds[mc])
            manifest["versionId"] = "0.1.57"
            for item in before.infolist():
                after.writestr(item.filename, json.dumps(manifest).encode() if item.filename == INDEX else before.read(item))
    keys = Path(os.environ["LOCALAPPDATA"]) / "BadlionRelease/TitansVServer/keys"
    subprocess.run(["node", str(ROOT / "tools/badlion-update.mjs"), "mods", str(packs), "53",
                    str(keys / "mods-private.pem"), str(PUBLIC)], check=True)
    (RELEASE / "keys").mkdir(exist_ok=True)
    shutil.copyfile(keys / "mods-public.txt", RELEASE / "keys/mods-public.txt")
    print("Signed catalog: seven variants and 31 packs", flush=True)

    previous = Path(previous_receipt["correspondingSources"]["artifact"])
    assert sha(previous) == previous_receipt["correspondingSources"]["sha256"]
    sources = NEW / "sources"
    sources.mkdir(exist_ok=True)
    source = update_source_archive(previous, sources / "Badlion-Client-0.1.57-sources.zip")
    dump(RELEASE / "prepared.json", dict(clientVersion="0.1.57", revision=53, published=False,
         baselineCatalogSha256=previous_receipt["catalogSha256"], catalogSha256=sha(PUBLIC / "mods.json"),
         builds=builds, deltas=delta_assets, correspondingSources=source))
    print(f"Prepared release {RELEASE}", flush=True)


if __name__ == "__main__":
    prepare()
