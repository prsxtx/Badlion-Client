"""Update local release records only after checking the live signed catalog."""
import base64
import hashlib
import json
import os
from pathlib import Path
import sys

from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT.parent / "docs/titans-port"
RELEASE = Path("D:/Badlion-Builds/0.1.57/release-53")
sys.path.insert(0, str(ROOT.parent / "branding/vserver"))
from publish import read_active


def load(file):
    return json.loads(file.read_text(encoding="utf-8-sig"))


def write(file, value):
    temporary = file.with_suffix(file.suffix + ".next")
    temporary.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    os.replace(temporary, file)


def main():
    published = load(RELEASE / "published.json")
    prepared = load(RELEASE / "prepared.json")
    old = load(DOCS / "artifacts-latest.json")
    base = load(DOCS / "client-0.1.56-release.json")
    candidates = load(ROOT / "build/stability-57/artifacts.json")
    qa = load(DOCS / "client-0.1.57-qa.json")
    assert old["buildVersion"] == "0.1.56" and published["published"] and published["revision"] == 53
    assert len(published["assets"]) == 46 and all(asset["fullHttpsVerified"] for asset in published["assets"])
    live = read_active("mods.json")
    assert hashlib.sha256(live).hexdigest() == published["catalogSha256"] == prepared["catalogSha256"]
    envelope = json.loads(live)
    key = base64.b64decode((RELEASE / "keys/mods-public.txt").read_text().strip(), validate=True)
    signature = base64.b64decode(envelope["signature"], validate=True)
    Ed25519PublicKey.from_public_bytes(key).verify(signature, envelope["payload"].encode())
    catalog = json.loads(envelope["payload"])
    assert catalog["revision"] == 53 and len(catalog["bundles"]) == 31
    assert hashlib.sha256(read_active("rollback.json")).hexdigest() == published["rollbackSha256"]

    tests = {record["minecraft"]:record for record in qa["versions"]}
    previous = {record["minecraft"]:record for record in old["versions"]}
    urls = {record["path"]:record for record in published["assets"]}
    versions = []
    for candidate in candidates:
        mc = candidate["minecraft"]
        build = prepared["builds"][mc]
        artifact = Path(candidate["artifact"])
        with artifact.open("rb") as stream:
            checksum = hashlib.file_digest(stream, "sha256").hexdigest()
        assert candidate["sha256"] == checksum == tests[mc]["sha256"]
        assert urls[f"files/{checksum}/{artifact.name}"]["sha256"] == checksum
        prior = previous[mc]
        versions.append(dict(
            minecraft=mc, loader=prior["loader"], sourceVersion=prior["sourceVersion"],
            sourceProjects=prior["sourceProjects"], buildVersion="0.1.57", artifactVersion="0.1.57",
            artifact=str(artifact), bytes=artifact.stat().st_size, sha256=checksum, sha1=build["hashes"]["sha1"],
            baselineVersion="0.1.56", baselineSha256=candidate["baselineSha256"],
            artifactChecksPassed=True, sourceBuildVerified=True, nativeEvidence=tests[mc], errors=[]))
    assert len(versions) == 7
    limits = [
        "Exact release artifacts passed isolated in-world tests on all seven supported Minecraft versions.",
        "Minecraft 26.2 additionally passed the Badlion and FWM menus with the supplied FWM 2.5.1 and the local mod list.",
        "The 26.2 F5 measurements were taken in a local world. Another Minecraft process started during the sample."
    ]
    receipt = dict(
        clientVersion="0.1.57", revision=53, signatureVerified=True, published=True,
        catalogSha256=published["catalogSha256"], verifiedAt=published["verifiedAt"],
        packCount=31, verifiedHttpsFiles=46, assetCount=38,
        rollbackVersion=base["rollbackVersion"], baselineVersion="0.1.56", versions=versions,
        correspondingSources=published["correspondingSources"], publicAssets=published["assets"],
        nativeEvidence="client-0.1.57-qa.json", releaseRecord=str(RELEASE / "published.json"),
        limits=limits, replayStatus="Momentan noch in Arbeit")
    write(DOCS / "client-0.1.57-release.json", receipt)
    write(DOCS / "client-0.1.57-final-verification.json",
          {**published, "sourceBuiltVersions":7, "verifiedHttpsFiles":46, "nativeStartupVersions":[v["minecraft"] for v in versions]})
    write(ROOT / "config/managed-client-artifacts.json", [dict(minecraft=v["minecraft"], sha1=v["sha1"]) for v in versions])
    write(DOCS / "artifacts-latest.json", dict(generated=published["verifiedAt"], buildVersion="0.1.57",
         logoSha256=old.get("logoSha256"), versions=versions, notes=limits))
    print("Release 0.1.57 recorded locally after verifying the live signature and all seven artifacts.", flush=True)


if __name__ == "__main__":
    main()
