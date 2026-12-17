"""Reconstruct a signed BAC client preview into a new instance directory."""

import argparse
import base64
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import tempfile
import urllib.request
from zipfile import ZipFile

from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

MAX_FILE = 1024 * 1024 * 1024
BLOCK = 4 * 1024 * 1024
MOD = re.compile(r"mods/[A-Za-z0-9_.+\-]+\.jar")


def verify(path, algorithm, expected, size):
    if path.stat().st_size != size:
        raise ValueError(f"Unexpected size for {path.name}")
    with path.open("rb") as stream:
        if hashlib.file_digest(stream, algorithm).hexdigest() != expected:
            raise ValueError(f"Unexpected {algorithm} for {path.name}")


def acquire(url, path, algorithm, expected, size):
    if not url.startswith("https://") or not 1 <= size <= MAX_FILE:
        raise ValueError(f"Invalid download for {path.name}")
    downloaded = 0
    with urllib.request.urlopen(url, timeout=30) as source, path.open("xb") as target:
        if not source.geturl().startswith("https://"):
            raise ValueError("Insecure download redirect")
        while chunk := source.read(BLOCK):
            downloaded += len(chunk)
            if downloaded > size:
                raise ValueError(f"Download exceeded the expected size for {path.name}")
            target.write(chunk)
    verify(path, algorithm, expected, size)


def manifest(channel, trusted, origin):
    if origin.startswith("https://"):
        with urllib.request.urlopen(origin, timeout=20) as response:
            if not response.geturl().startswith("https://"):
                raise ValueError("Insecure preview manifest redirect")
            data = response.read(64 * 1024 + 1)
    else:
        data = Path(origin).read_bytes()
    if len(data) > 64 * 1024:
        raise ValueError("Preview manifest is too large")
    envelope = json.loads(data)
    payload = envelope["payload"].encode()
    key = Ed25519PublicKey.from_public_bytes(base64.b64decode(trusted.read_bytes().strip(), validate=True))
    key.verify(base64.b64decode(envelope["signature"], validate=True), payload)
    verified = json.loads(payload)
    if verified["channel"] != channel:
        raise ValueError("Unexpected preview channel")
    return verified


def reconstruct(plan, original, changed, destination):
    base_size, final_size = plan["sourceSize"], plan["targetSize"]
    if plan["format"] != 1 or not 1 <= base_size <= MAX_FILE or not 1 <= final_size <= MAX_FILE:
        raise ValueError("Unsupported client patch")
    verify(original, "sha256", plan["sourceSha256"], base_size)
    total = 0
    with original.open("rb") as source, destination.open("xb") as target:
        for operation in plan["operations"]:
            size = operation["length"]
            if not 1 <= size <= BLOCK or total + size > final_size:
                raise ValueError("Client patch block is out of bounds")
            if operation["kind"] == "copy":
                offset = operation["offset"]
                if offset < 0 or offset + size > base_size:
                    raise ValueError("Client patch base range is out of bounds")
                source.seek(offset)
                data = source.read(size)
            elif operation["kind"] == "range":
                data = changed.read(size)
            else:
                raise ValueError("Unrecognized client patch block")
            if len(data) != size or hashlib.sha256(data).hexdigest() != operation["sha256"]:
                raise ValueError("Client patch block was changed")
            target.write(data)
            total += size
        if changed.read(1):
            raise ValueError("Unexpected data following the patch")
    verify(destination, "sha256", plan["targetSha256"], final_size)


def install(args):
    lookup = manifest("bac-preview", args.public_key, args.manifest)
    release, = (record for record in lookup["clients"] if record["minecraft"] == args.minecraft)
    target = args.destination.resolve()
    if target.exists():
        raise ValueError("Choose a new instance directory")
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="bac-client-", dir=target.parent) as temp:
        temp = Path(temp)
        patch = temp / "patch.zip"
        delivery = release["patch"]
        if args.patch:
            patch = args.patch.resolve()
            verify(patch, "sha256", delivery["sha256"], delivery["bytes"])
        else:
            acquire(delivery["url"], patch, "sha256", delivery["sha256"], delivery["bytes"])
        staging = temp / "instance"
        mods = staging / "mods"
        mods.mkdir(parents=True)
        with ZipFile(patch) as archive:
            plan = json.loads(archive.read("plan.json"))
            instance = json.loads(archive.read("instance.json"))
            if plan["targetSha256"] != release["clientSha256"] or instance["minecraft"] != args.minecraft:
                raise ValueError("Patch and release describe different clients")
            base = args.base.resolve() if args.base else temp / "base.jar"
            if not args.base:
                acquire(instance["baseUrl"], base, "sha256", plan["sourceSha256"], plan["sourceSize"])
            name = instance["client"]
            if not MOD.fullmatch("mods/" + name):
                raise ValueError("Invalid client filename")
            archive_path = mods / name
            with archive.open("payload.bin") as data:
                reconstruct(plan, base, data, archive_path)
            if not args.client_only:
                for item in instance["files"]:
                    if not MOD.fullmatch(item["path"]):
                        raise ValueError("Invalid dependency path")
                    name = PurePosixPath(item["path"]).name
                    file = mods / name
                    checksum, size = item["hashes"]["sha512"], item["fileSize"]
                    cached = args.mods_cache / name if args.mods_cache else None
                    if cached and cached.is_file():
                        verify(cached, "sha512", checksum, size)
                        shutil.copyfile(cached, file)
                        verify(file, "sha512", checksum, size)
                    else:
                        acquire(item["downloads"][0], file, "sha512", checksum, size)
                for name in archive.namelist():
                    if not name.startswith("overrides/") or name.endswith("/"):
                        continue
                    relative = PurePosixPath(name.removeprefix("overrides/"))
                    if relative.is_absolute() or ".." in relative.parts or any("\\" in part or ":" in part for part in relative.parts):
                        raise ValueError("Invalid preview override path")
                    file = staging.joinpath(*relative.parts)
                    file.parent.mkdir(parents=True, exist_ok=True)
                    with file.open("xb") as stream:
                        stream.write(archive.read(name))
                (staging / "bac-instance.json").write_text(json.dumps({
                    "minecraft": instance["minecraft"], "dependencies": instance["dependencies"],
                    "java": "Oracle OpenJDK 25+36-3489", "clientSha256": plan["targetSha256"],
                }, indent=2) + "\n", encoding="utf-8")
        os.rename(staging, target)
    print(f"Verified BAC preview instance at {target}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("minecraft")
    parser.add_argument("destination", type=Path)
    parser.add_argument("--manifest", required=True)
    parser.add_argument("--public-key", required=True, type=Path)
    parser.add_argument("--base", type=Path)
    parser.add_argument("--patch", type=Path)
    parser.add_argument("--mods-cache", type=Path)
    parser.add_argument("--client-only", action="store_true")
    install(parser.parse_args())


if __name__ == "__main__":
    main()
