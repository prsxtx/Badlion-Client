"""Sign and verify a local BAC package. The staging key is ephemeral by design."""

import argparse
import hashlib
import json
from pathlib import Path

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey

METADATA = {"release.json", "release.sig", "release-staging.pub"}


def inventory(folder: Path) -> list[dict]:
    artifacts = []
    for path in sorted(folder.rglob("*")):
        if path.is_symlink():
            raise ValueError(f"Package cannot contain symlinks: {path.name}")
        if not path.is_file() or path.relative_to(folder).as_posix() in METADATA:
            continue
        with path.open("rb") as file:
            digest = hashlib.file_digest(file, "sha256").hexdigest()
        artifacts.append({"path": path.relative_to(folder).as_posix(), "bytes": path.stat().st_size, "sha256": digest})
    if not artifacts:
        raise ValueError("The package is empty")
    return artifacts


def sign(folder: Path, version: str) -> None:
    key = Ed25519PrivateKey.generate()
    payload = (json.dumps({"version": version, "channel": "local-staging", "files": inventory(folder)},
                          sort_keys=True, indent=2) + "\n").encode()
    (folder / "release.json").write_bytes(payload)
    (folder / "release.sig").write_bytes(key.sign(payload))
    (folder / "release-staging.pub").write_bytes(key.public_key().public_bytes(
        serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo))


def verify(folder: Path, trusted_key: Path) -> int:
    key = serialization.load_pem_public_key(trusted_key.read_bytes())
    if not isinstance(key, Ed25519PublicKey):
        raise ValueError("Expected an Ed25519 staging key")
    payload = (folder / "release.json").read_bytes()
    key.verify((folder / "release.sig").read_bytes(), payload)
    metadata = json.loads(payload)
    files = inventory(folder)
    if metadata["channel"] != "local-staging" or metadata["files"] != files:
        raise ValueError("Package contents differ from the signed staging manifest")
    return len(files)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--sign", metavar="VERSION")
    parser.add_argument("--verify", type=Path, metavar="TRUSTED_PUBLIC_KEY")
    args = parser.parse_args()
    if bool(args.sign) == bool(args.verify):
        parser.error("Provide exactly one of --sign VERSION and --verify TRUSTED_PUBLIC_KEY")
    if args.sign:
        sign(args.folder, args.sign)
    else:
        print(f"Verified {verify(args.folder, args.verify)} staging artifacts")


if __name__ == "__main__":
    main()
