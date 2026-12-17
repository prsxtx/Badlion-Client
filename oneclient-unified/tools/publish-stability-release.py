"""Verify the exact 0.1.57 assets over HTTPS before activating revision 53."""
import concurrent.futures
from datetime import datetime
import hashlib
import importlib.util
import json
from pathlib import Path, PurePosixPath
import sys
import time
import urllib.parse
import urllib.request
from uuid import uuid4

spec = importlib.util.spec_from_file_location("prepare_stability_release", Path(__file__).with_name("prepare-stability-release.py"))
prepare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(prepare)
DOCS, OLD, PUBLIC, RELEASE = prepare.DOCS, prepare.OLD, prepare.PUBLIC, prepare.RELEASE
load, sha, dump = prepare.load, prepare.sha, prepare.dump

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT.parent / "branding/vserver"))
import publish
from bootstrap import HTTPS, upload_connection
sys.path.insert(0, str(ROOT / "build/inspection"))
from esp_sftp_delta import upload_delta


def verify_large(relative, digest, size):
    """Hash every byte via bounded HTTPS ranges; retry only the failed range."""
    url = HTTPS + "/badlion/" + urllib.parse.quote(relative.as_posix(), safe="/")
    total = hashlib.sha256()
    block_size = 8 * 1024 * 1024
    for start in range(0, size, block_size):
        length = min(block_size, size - start)
        end = start + length - 1
        for attempt in range(4):
            try:
                request = urllib.request.Request(url, headers={
                    "Range": f"bytes={start}-{end}", "Accept-Encoding": "identity", "Cache-Control":"no-cache"
                })
                with urllib.request.urlopen(request, timeout=30) as response:
                    if response.status != 206 or response.headers.get("Content-Range") != f"bytes {start}-{end}/{size}":
                        raise ValueError(f"Unexpected range response for {relative.name}")
                    data = response.read(length + 1)
                    if len(data) != length:
                        raise IOError("Incomplete HTTPS range")
                total.update(data)
                break
            except (OSError, ValueError, TimeoutError) as error:
                if attempt == 3:
                    raise
                print(f"{relative.name}: retrying range from {start} ({type(error).__name__})", flush=True)
                time.sleep(2 * (attempt + 1))
        if end == size - 1 or (end+1) % (128 * 1024 * 1024) == 0:
            print(f"{relative.name}: {(end+1)/1e6:.0f}/{size/1e6:.0f} MB checked", flush=True)
    if total.hexdigest() != digest:
        raise ValueError(f"HTTPS SHA-256 differs for {relative}")
    return dict(path=relative.as_posix(), sha256=digest, bytes=size, fullHttpsVerified=True)


def verify_asset(relative, file, digest):
    size = file.stat().st_size
    if size > 16 * 1024 * 1024:
        return verify_large(relative, digest, size)
    publish.verify_https(relative, digest)
    return dict(path=relative.as_posix(), sha256=digest, bytes=size, fullHttpsVerified=True)


def activate(sftp, envelope, expected):
    if publish.read_active("mods.json") != expected:
        raise RuntimeError("The live catalog changed during verification")
    name = "/public/.mods.json.upload-" + uuid4().hex
    try:
        with sftp.open(name, "x+b") as target:
            target.write(envelope)
        sftp.chmod(name, 0o644)
        sftp.posix_rename(name, "/public/mods.json")
    finally:
        try:
            sftp.remove(name)
        except FileNotFoundError:
            pass


def main():
    prepared = load(RELEASE / "prepared.json")
    baseline = load(DOCS / "artifacts-latest.json")
    previous_receipt = load(DOCS / "client-0.1.56-release.json")
    rows = {r["sha256"]:r for r in load(ROOT / "build/stability-57/artifacts.json")}
    assert prepared["clientVersion"] == "0.1.57" and prepared["revision"] == 53 and len(rows) == 7
    assert baseline["buildVersion"] == "0.1.56"
    active = publish.read_active("mods.json")
    assert active and hashlib.sha256(active).hexdigest() in {
        prepared["baselineCatalogSha256"], prepared["catalogSha256"]
    }, "Unknown live catalog. Review its revision before publishing."
    rollback = publish.read_active("rollback.json")
    assert rollback == (OLD / "public/rollback.json").read_bytes()
    envelope, assets = publish.mod_assets(PUBLIC, active)
    assert hashlib.sha256(envelope).hexdigest() == prepared["catalogSha256"] and len(assets) == 38
    for delta in prepared["deltas"]:
        relative = PurePosixPath(delta["path"])
        local = PUBLIC.joinpath(*relative.parts)
        assert sha(local) == delta["sha256"]
        assets.append((relative, local, delta["sha256"]))
    source = prepared["correspondingSources"]
    source_file = Path(source["artifact"])
    source_relative = PurePosixPath("sources") / source_file.name
    assert sha(source_file) == source["sha256"]
    assets.append((source_relative, source_file, source["sha256"]))
    prior_source = previous_receipt["correspondingSources"]
    assert sha(Path(prior_source["artifact"])) == prior_source["sha256"]
    assert len(assets) == 46 and sum(relative.suffix == ".jar" for relative, _, _ in assets) == 7

    cache = RELEASE / "verified-assets"
    cache.mkdir(exist_ok=True)
    def checked(relative, file, digest):
        record_file = cache / (digest + ".json")
        if record_file.exists():
            record = load(record_file)
            if (record["sha256"] == digest and record["path"] == relative.as_posix()
                    and record["bytes"] == file.stat().st_size and record["fullHttpsVerified"]):
                return record
        record = verify_asset(relative, file, digest)
        dump(record_file, record)
        return record

    identity = Path.home() / ".ssh/badlion-release/badlion_release_ed25519"
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        futures = []
        with upload_connection(identity) as client, client.open_sftp() as sftp:
            # Start the large checks first. No upload writes the live catalog.
            for relative, file, digest in sorted(assets, key=lambda a: a[1].stat().st_size, reverse=True):
                if relative.suffix == ".jar":
                    upload_delta(sftp, relative, file, rows[digest], baseline, RELEASE)
                elif relative == source_relative:
                    publish.ensure_directory(sftp, relative.parent)
                    source_base = {"versions":[dict(minecraft="sources", sha256=prior_source["sha256"],
                                                    artifact=prior_source["artifact"])]}
                    source_row = dict(minecraft="sources", baselineSha256=prior_source["sha256"], sha256=digest,
                                      changedEntries=source["changedEntries"])
                    upload_delta(sftp, relative, file, source_row, source_base, RELEASE,
                                 source_relative=relative.parent / Path(prior_source["artifact"]).name)
                else:
                    publish.upload_asset(sftp, relative, file, digest)
                futures.append(pool.submit(checked, relative, file, digest))
            verification = [future.result() for future in concurrent.futures.as_completed(futures)]
        if len(verification) != len(assets) or any(not item["fullHttpsVerified"] for item in verification):
            raise RuntimeError("The upload is missing HTTPS verification")
    if publish.read_active("rollback.json") != rollback:
        raise RuntimeError("The reviewed rollback changed while the release was staged")
    if envelope != active:
        with upload_connection(identity) as client, client.open_sftp() as sftp:
            activate(sftp, envelope, active)
    if publish.read_active("mods.json") != envelope:
        raise RuntimeError("The launcher still sees a different catalog")
    dump(RELEASE / "published.json", dict(
        published=True, revision=53, clientVersion="0.1.57", signatureVerified=True,
        verifiedAt=datetime.now().astimezone().isoformat(),
        catalogSha256=prepared["catalogSha256"], rollbackSha256=hashlib.sha256(rollback).hexdigest(),
        assets=sorted(verification, key=lambda item:item["path"]),
        correspondingSources={**source, "httpsVerified":True}))
    print("Revision 53 active. All 46 release assets verified over HTTPS.", flush=True)


if __name__ == "__main__":
    main()
