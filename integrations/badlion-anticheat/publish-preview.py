"""Publish the tested BAC preview as an independent, signed download."""

import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
import importlib.util
import json
import os
from pathlib import Path, PurePosixPath
import re
import sys
from uuid import uuid4
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

ROOT = Path(__file__).resolve().parents[2]
BAC = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT / "branding/vserver"))
import publish

VERSIONS = {"1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3"}
INDEX = "modrinth.index.json"
CHANNEL = "bac-preview.json"
MODS = re.compile(r"mods/[A-Za-z0-9_.+\-]+\.jar")


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def digest(path, algorithm="sha256"):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def signed_json(value, secret, public):
    payload = json.dumps(value, ensure_ascii=True, sort_keys=True, separators=(",", ":"))
    signature = secret.sign(payload.encode("ascii"))
    public.verify(signature, payload.encode("ascii"))
    return (json.dumps({"payload": payload, "signature": base64.b64encode(signature).decode("ascii")}) + "\n").encode()


def get_catalog(baseline, public):
    envelope = (baseline / "public/mods.json").read_bytes()
    receipt = load(baseline / "published.json")
    if not receipt["published"] or hashlib.sha256(envelope).hexdigest() != receipt["catalogSha256"]:
        raise ValueError("The baseline catalog does not match the reviewed release")
    wrapped = json.loads(envelope)
    public.verify(base64.b64decode(wrapped["signature"], validate=True), wrapped["payload"].encode())
    return envelope, json.loads(wrapped["payload"])


def read_pack(baseline, catalog, flavor, version):
    item, = (row for row in catalog["bundles"] if row["minecraft"] == version
             and row["id"].startswith(flavor + "-"))
    file = baseline / f"public/bundles/{item['sha256']}.mrpack"
    if digest(file) != item["sha256"]:
        raise ValueError(f"{version} {flavor} bundle hash changed")
    with ZipFile(file) as archive:
        if len(set(archive.namelist())) != len(archive.infolist()):
            raise ValueError("Duplicate bundle entries")
        return json.loads(archive.read(INDEX)), {name: archive.read(name) for name in archive.namelist()
                                                if name != INDEX and not name.endswith("/")}


def capture_for(candidates, version):
    folder = "reference-capture-runtime"
    if version == "26.3":
        folder += "-vanilla-menu-opengl"
    result = load(candidates / folder / f"{version}.json")
    if result["authenticating"] or result["version"] != version:
        raise ValueError(f"Unrecognized capture for {version}")
    if version == "26.3" and (not result["vanillaMenu"] or result["stableSeconds"] < 45):
        raise ValueError("The 26.3 compatibility capture is incomplete")
    return result


def verified_profile(path, record, client, public):
    if digest(path) != record["profileSha256"]:
        raise ValueError(f"Profile checksum changed for {record['minecraft']}")
    payload, signature = [base64.b64decode(line, validate=True) for line in path.read_bytes().strip().splitlines()]
    public.verify(signature, b"Badlion/BAC/StartProfile/v1\n" + payload)
    entries = dict(line.split("=", 1) for line in payload.decode("ascii").splitlines())
    if (entries["minecraft"] != record["minecraft"] or entries["file.oneclient_unified"] != client["sha256"]
            or int(entries["expires-at"]) < datetime.now(timezone.utc).timestamp() * 1000):
        raise ValueError("Invalid or expired profile for the reviewed client")
    for key in ("version", "executable", "vm-library", "modules"):
        if not re.fullmatch(r"[a-f0-9]{64}", entries["file.bac.runtime." + key]):
            raise ValueError("Incomplete Java profile")


def config_overrides(entries, profile, capture):
    entries[f"overrides/config/badlion-bac-profiles/{profile.name}"] = profile.read_bytes()
    entries["overrides/config/badlion-anticheat.properties"] = (
        b"servers=\nrequire-signed-profile=true\nrequire-runtime-profile=true\n")
    if capture.get("vanillaMenu"):
        name = "overrides/config/polyplus-mainmenu.json"
        initial = json.loads(entries.get(name, b"{}"))
        initial.update(useVanillaMainMenu=True, migratedFromLegacyConfig=True)
        entries[name] = (json.dumps(initial, indent=2) + "\n").encode()


def write_zip(path, entries):
    temporary = path.with_suffix(path.suffix + ".partial")
    with ZipFile(temporary, "w", ZIP_DEFLATED) as archive:
        for name, value in sorted(entries.items()):
            entry = ZipInfo(name, (2026, 12, 14, 0, 0, 0))
            entry.compress_type = ZIP_DEFLATED
            archive.writestr(entry, value)
    with ZipFile(temporary) as archive:
        if archive.testzip() is not None or len(archive.infolist()) != len(entries):
            raise ValueError(f"Could not verify {path.name}")
    os.replace(temporary, path)


def asset(path, checksum=None):
    checksum = checksum or digest(path)
    relative = PurePosixPath("files", checksum, path.name)
    return relative, path, checksum


def describe(item):
    relative, path, checksum = item
    return {"url": publish.HTTPS + "/badlion/" + relative.as_posix(), "sha256": checksum, "bytes": path.stat().st_size}


def reviewed_base(baseline, entry):
    base_url, = entry["downloads"]
    prefix = publish.HTTPS + "/badlion/files/"
    if not base_url.startswith(prefix):
        raise ValueError("The original JAR does not use the verified release origin")
    checksum, name = base_url[len(prefix):].split("/", 1)
    if not re.fullmatch(r"[a-f0-9]{64}", checksum) or name != PurePosixPath(entry["path"]).name:
        raise ValueError("Invalid original release asset")
    copies = (baseline / "public/files" / checksum / name, baseline.parent / name)
    base = next((path for path in copies if path.is_file()), None)
    if base is None or digest(base) != checksum or base.stat().st_size != entry["fileSize"]:
        raise ValueError(f"Missing original bytes for {name}")
    return base, base_url


def build_patch(delta, args, candidate, base, url, entries, manifest, client_item, version):
    plan = delta.build_plan(base, candidate)
    delta.verify_plan(plan, base, candidate)
    payload = bytearray()
    with candidate.open("rb") as source:
        for operation in plan["operations"]:
            if operation["kind"] == "range":
                source.seek(operation["offset"])
                payload.extend(source.read(operation["length"]))
                if len(payload) > 48 * 1024 * 1024:
                    raise ValueError(f"The patch would be unexpectedly large for {version}")
    content = {name: data for name, data in entries.items() if name.startswith("overrides/")}
    content["plan.json"] = json.dumps(plan, separators=(",", ":")).encode()
    content["payload.bin"] = bytes(payload)
    content["instance.json"] = json.dumps({
        "baseUrl": url, "client": candidate.name, "minecraft": version,
        "dependencies": manifest["dependencies"],
        "files": [item for item in manifest["files"] if item is not client_item],
    }, ensure_ascii=True, sort_keys=True).encode()
    patch = args.output / f"Badlion-BAC-Preview-{version}-Client.zip"
    write_zip(patch, content)
    return asset(patch)


def build(args, secret, public, raw_public):
    active_catalog, catalog = get_catalog(args.baseline, public)
    candidate_rows = load(args.clients / "artifacts.json")
    receipt = load(args.profiles / "signed-profiles.json")
    clients = {item["minecraft"]: item for item in candidate_rows["versions"]}
    profiles = {item["minecraft"]: item for item in receipt["profiles"]}
    if candidate_rows["published"] or set(clients) != VERSIONS or set(profiles) != VERSIONS:
        raise ValueError("Expected the complete reviewed preview of seven clients")

    args.output.mkdir(parents=True, exist_ok=True)
    assets = []
    matrix = []
    spec = importlib.util.spec_from_file_location("client_delta", ROOT / "oneclient-unified/tools/build-client-delta.py")
    delta = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(delta)
    kit = {
        "README.md": (BAC / "BAC-PREVIEW-DOWNLOAD.md").read_bytes(),
        "docs/BAC-0.4.0-REPORT.md": (BAC / "BAC-0.4.0-REPORT.md").read_bytes(),
        "docs/BAC-0.4.0-STAGING-FOLLOWUP.md": (BAC / "BAC-0.4.0-STAGING-FOLLOWUP.md").read_bytes(),
        "docs/BAC-STAGING.md": (BAC / "BAC-STAGING.md").read_bytes(),
        "config/velocity-config.properties": (BAC / "velocity/src/main/resources/config.properties").read_bytes(),
        "config/paper-config.yml": (BAC / "paper/src/main/resources/config.yml").read_bytes(),
        "staging/prepare-staging-matrix.ps1": (BAC / "prepare-staging-matrix.ps1").read_bytes(),
        "staging/start-staging-matrix.ps1": (BAC / "start-staging-matrix.ps1").read_bytes(),
        "staging/staging-loopback-blocklist.java": (BAC / "staging-loopback-blocklist.java").read_bytes(),
        "install-preview-client.py": (BAC / "install-preview-client.py").read_bytes(),
        "release-public.txt": base64.b64encode(raw_public) + b"\n",
    }
    for name in ("BAC-ARCHITECTURE.md", "BAC-DETECTION-CHECKS.md", "BAC-PERFORMANCE.md",
                 "BAC-SECURITY.md", "BAC-TEST-REPORT.md", "BAC-RELEASE-CHECKLIST.md", "BAC-0.3.0-REPORT.md",
                 "BAC-PRIVACY.md", "BAC-PROTOCOL.md"):
        kit[f"docs/{name}"] = (BAC / name).read_bytes()
    kit["docs/README.md"] = (BAC / "README.md").read_bytes()
    for name in ("README.md", "BAC-WINDOWS-QUALIFICATION.md"):
        kit[f"docs/windows-kernel/{name}"] = (BAC / "windows-kernel" / name).read_bytes()
    for component in ("velocity", "paper"):
        name = f"badlion-anticheat-{component}-0.4.0-rc.1.jar"
        kit[f"plugins/{component}/{name}"] = (BAC / component / "target" / name).read_bytes()

    for version in sorted(VERSIONS):
        client = clients[version]
        profile_row = profiles[version]
        capture = capture_for(args.clients, version)
        jar = Path(client["artifact"])
        if digest(jar) != client["sha256"] or client["sha256"] != capture["candidateSha256"]:
            raise ValueError(f"The tested client JAR changed for {version}")
        if jar.name != profile_row["client"] or client["sha256"] != profile_row["clientSha256"]:
            raise ValueError(f"The profile receipt disagrees with {version}")
        profile = args.profiles / "signed-profiles" / profile_row["profile"]
        verified_profile(profile, profile_row, client, public)
        manifest, entries = read_pack(args.baseline, catalog, "performance", version)
        entry, = (item for item in manifest["files"] if item.get("id") == "badlion-client")
        base, base_url = reviewed_base(args.baseline, entry)
        entry.update(path="mods/" + jar.name, hashes={"sha1": digest(jar, "sha1"), "sha512": digest(jar, "sha512")},
                     fileSize=jar.stat().st_size)
        files = [item for item in manifest["files"] if item["path"] not in capture.get("omittedMods", [])]
        if version != "1.8.9" and not any("notenoughcrashes-" in item["path"] for item in files):
            utility, _ = read_pack(args.baseline, catalog, "utility", version)
            dependency, = (item for item in utility["files"] if item["path"].startswith("mods/notenoughcrashes-"))
            files.append(dependency)
        staged = {path.name for path in (Path(capture["instance"]) / "mods").glob("*.jar")}
        expected = {PurePosixPath(item["path"]).name for item in files}
        if (len(files) != len(expected) or staged != expected or any(not MODS.fullmatch(item["path"]) for item in files)):
            raise ValueError(f"The import pack differs from the tested mods in {version}: {sorted(staged ^ expected)}")
        for item in files:
            path = Path(capture["instance"]) / item["path"]
            if digest(path, "sha512") != item["hashes"]["sha512"]:
                raise ValueError(f"The captured mod hash changed: {path.name}")
            item["env"] = {**item.get("env", {}), "client": "required"}
        if version == "1.8.9":
            manifest["dependencies"]["ornithe"] = manifest["dependencies"].pop("fabric-loader")
        manifest.update(formatVersion=1, game="minecraft", name=f"Badlion BAC Preview {version}",
                        versionId="0.4.0-rc.1", files=files)
        config_overrides(entries, profile, capture)
        patch_asset = build_patch(delta, args, jar, base, base_url, entries, manifest, entry, version)
        assets.append(patch_asset)
        kit[f"profiles/{profile.name}"] = profile.read_bytes()
        matrix.append({"minecraft": version, "client": jar.name, "clientSha256": client["sha256"],
                       "patch": describe(patch_asset), "dependencies": manifest["dependencies"],
                       "profile": profile.name, "profileSha256": digest(profile), "vanillaMenu": bool(capture.get("vanillaMenu"))})
        print(f"{version}: profile, exact captured mod list and {patch_asset[1].stat().st_size:,}-byte client patch verified", flush=True)

    kit["client-downloads.json"] = (json.dumps(matrix, indent=2) + "\n").encode()
    kit["release.json"] = signed_json({"version": "0.4.0-rc.1", "channel": "bac-preview",
                                      "files": {name: hashlib.sha256(value).hexdigest() for name, value in kit.items()}},
                                     secret, public)
    archive = args.output / "Badlion-BAC-0.4.0-rc.1-Preview.zip"
    write_zip(archive, kit)
    kit_asset = asset(archive)
    return active_catalog, kit_asset, assets, matrix


def send_asset(item, identity):
    relative, path, checksum = item
    with publish.upload_connection(identity) as ssh, ssh.open_sftp() as sftp:
        sftp.get_channel().settimeout(90)
        publish.upload_asset(sftp, relative, path, checksum)
    publish.verify_https(relative, checksum)
    print(f"HTTPS verified: {path.name}", flush=True)


def send_channel(envelope, public, identity, live_catalog, preexisting):
    payload = json.loads(envelope)
    public.verify(base64.b64decode(payload["signature"]), payload["payload"].encode())
    temporary = f"/public/.{CHANNEL}.{uuid4().hex}.upload"
    with publish.upload_connection(identity) as ssh, ssh.open_sftp() as sftp:
        if publish.read_active("mods.json") != live_catalog or publish.read_active(CHANNEL) != preexisting:
            raise ValueError("An active catalog changed during publication")
        try:
            with sftp.open(temporary, "x+b") as output:
                output.write(envelope)
            sftp.chmod(temporary, 0o644)
            sftp.posix_rename(temporary, "/public/" + CHANNEL)
        finally:
            try:
                sftp.remove(temporary)
            except FileNotFoundError:
                pass
    publish.verify_https(CHANNEL, hashlib.sha256(envelope).hexdigest())


def ready_asset(output, data):
    name = data["url"].rsplit("/", 1)[-1]
    if not re.fullmatch(r"[A-Za-z0-9._-]+\.zip", name):
        raise ValueError("Invalid prepared asset name")
    item = asset(output / name)
    if describe(item) != data:
        raise ValueError(f"Prepared asset differs from the signed index: {name}")
    return item


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for argument in ("clients", "profiles", "baseline", "output", "identity"):
        parser.add_argument(argument, type=Path)
    parser.add_argument("--publish", action="store_true")
    parser.add_argument("--prepared", action="store_true", help="Publish the already verified output without rebuilding it.")
    args = parser.parse_args()
    keys = Path(os.environ["LOCALAPPDATA"]) / "BadlionRelease/TitansVServer/keys"
    pinned = BAC / "shared/src/main/resources/META-INF/badlion/bac/release-public.txt"
    raw_public = base64.b64decode(pinned.read_bytes().strip().splitlines()[0], validate=True)
    public = Ed25519PublicKey.from_public_bytes(raw_public)
    secret = serialization.load_pem_private_key((keys / "mods-private.pem").read_bytes(), password=None)
    if secret.public_key().public_bytes_raw() != raw_public:
        raise ValueError("Wrong official release signing key")
    if args.prepared:
        live_catalog, _ = get_catalog(args.baseline, public)
        envelope = (args.output / CHANNEL).read_bytes()
        signed = json.loads(envelope)
        public.verify(base64.b64decode(signed["signature"], validate=True), signed["payload"].encode())
        preview = json.loads(signed["payload"])
        if preview["channel"] != "bac-preview" or {item["minecraft"] for item in preview["clients"]} != VERSIONS:
            raise ValueError("Prepared index does not contain the tested preview matrix")
        kit = ready_asset(args.output, preview["serverKit"])
        assets = [ready_asset(args.output, item["patch"]) for item in preview["clients"]]
    else:
        live_catalog, kit, assets, matrix = build(args, secret, public, raw_public)
        preview = {"version": "0.4.0-rc.1", "channel": "bac-preview", "serverKit": describe(kit),
                   "clients": matrix, "authenticatedStagingJoinsVerified": False, "kernelDriverIncluded": False}
        envelope = signed_json(preview, secret, public)
        (args.output / CHANNEL).write_bytes(envelope)
    if not args.publish:
        return
    if publish.read_active("mods.json") != live_catalog:
        raise ValueError("Active client catalog differs from the reviewed baseline")
    preexisting = publish.read_active(CHANNEL)
    if preexisting is not None and preexisting != envelope:
        raise ValueError("An existing public BAC preview needs a reviewed replacement")
    with ThreadPoolExecutor(max_workers=3) as pool:
        list(pool.map(lambda item: send_asset(item, args.identity), assets))
    send_asset(kit, args.identity)
    send_channel(envelope, public, args.identity, live_catalog, preexisting)
    result = dict(preview, published=True, publishedAt=datetime.now(timezone.utc).isoformat(),
                  index=publish.HTTPS + "/badlion/" + CHANNEL,
                  unchangedModsCatalogSha256=hashlib.sha256(live_catalog).hexdigest())
    (args.output / "published.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print("BAC preview and all signed artifacts verified over HTTPS", flush=True)


if __name__ == "__main__":
    main()
