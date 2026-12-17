"""Publish the prepared Badlion release over its restricted SFTP account."""

import argparse
import base64
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import stat
import urllib.error
import urllib.parse
import urllib.request
from uuid import uuid4

from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

from bootstrap import HTTPS, release_files, upload_connection


def digest_file(file):
    with file.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def verify_https(relative, digest):
    url = HTTPS + "/badlion/" + urllib.parse.quote(str(relative), safe="/")
    with urllib.request.urlopen(url, timeout=35) as response:
        verified = hashlib.file_digest(response, "sha256").hexdigest()
    if verified != digest:
        raise ValueError(f"HTTPS-Datei weicht vom vorbereiteten Release ab: {relative}")


def read_active(name):
    try:
        with urllib.request.urlopen(HTTPS + "/badlion/" + name, timeout=15) as response:
            return response.read(1024 * 1024 + 1)
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return None
        raise


def mod_assets(public, active):
    envelope, bundles = release_files(public)
    wrapper = json.loads(envelope)
    key = (public.parent / "keys" / "mods-public.txt").read_text(encoding="ascii").strip()
    Ed25519PublicKey.from_public_bytes(base64.b64decode(key, validate=True)).verify(
        base64.b64decode(wrapper["signature"], validate=True), wrapper["payload"].encode(),
    )
    revision = json.loads(wrapper["payload"])["revision"]
    if active is not None:
        previous = json.loads(json.loads(active)["payload"])["revision"]
        if revision < previous or (revision == previous and envelope != active):
            raise ValueError("Der Server enthält bereits eine neuere oder abweichende Mod-Revision.")
    assets = [(PurePosixPath("bundles", name), file, name.removesuffix(".mrpack"))
              for name, file in bundles.items()]
    for file in sorted((public / "files").glob("*/*.jar")):
        relative = PurePosixPath(file.relative_to(public).as_posix())
        digest = relative.parent.name
        if not re.fullmatch(r"[a-f0-9]{64}", digest) or digest_file(file) != digest:
            raise ValueError(f"Ungültiges Mod-Asset: {relative}")
        assets.append((relative, file, digest))
    return envelope, assets


def launcher_assets(public, active):
    envelope = (public / "launcher.json").read_bytes()
    manifest = json.loads(envelope)
    if active is not None and json.loads(active)["version"] == manifest["version"] and envelope != active:
        raise ValueError("Diese Launcher-Version wurde bereits mit einem anderen Paket veröffentlicht.")
    platform = manifest["platforms"]["windows-x86_64"]
    origin = HTTPS + "/badlion/"
    if not platform["url"].startswith(origin) or platform["format"] != "nsis":
        raise ValueError("Der Installer muss auf dem eingerichteten HTTPS-Kanal liegen.")
    relative = PurePosixPath(urllib.parse.unquote(platform["url"][len(origin):]))
    if (len(relative.parts) != 3 or relative.parts[0] != "launcher"
            or relative.parts[1] != manifest["version"]
            or not re.fullmatch(r"[A-Za-z0-9_. -]+-setup\.exe", relative.name)):
        raise ValueError("Der Installer hat einen ungültigen Release-Pfad.")
    file = public.joinpath(*relative.parts)
    digest = digest_file(file)
    identity = re.search(r"-(\d+)-([0-9a-f]{64})-setup\.exe$", relative.name)
    if identity and (int(identity[1]) != file.stat().st_size or identity[2] != digest):
        raise ValueError("Dateigröße oder Prüfsumme im Installer-Pfad stimmen nicht.")
    return envelope, [(relative, file, digest)]


def ensure_directory(sftp, path):
    current = PurePosixPath("/public")
    for part in path.parts:
        current = current / part
        try:
            sftp.mkdir(str(current), mode=0o755)
        except OSError:
            if not stat.S_ISDIR(sftp.lstat(str(current)).st_mode):
                raise


def upload_asset(sftp, relative, local, digest):
    remote = str(PurePosixPath("/public") / relative)
    try:
        with sftp.open(remote, "rb") as source:
            source.prefetch(file_size=source.stat().st_size, max_concurrent_requests=32)
            if hashlib.file_digest(source, "sha256").hexdigest() != digest:
                raise ValueError(f"Ein vorhandenes Release-Asset hat andere Inhalte: {relative}")
        return
    except FileNotFoundError:
        pass
    ensure_directory(sftp, relative.parent)
    temporary = remote + ".upload-" + uuid4().hex
    try:
        sftp.put(str(local), temporary, confirm=True)
        sftp.chmod(temporary, 0o644)
        sftp.rename(temporary, remote)
    finally:
        try:
            sftp.remove(temporary)
        except FileNotFoundError:
            pass


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("channel", choices=("mods", "launcher"))
    parser.add_argument("--public", type=Path, required=True)
    parser.add_argument("--identity", type=Path, required=True)
    args = parser.parse_args()
    name = args.channel + ".json"
    active = read_active(name)
    build = mod_assets if args.channel == "mods" else launcher_assets
    envelope, assets = build(args.public, active)
    with upload_connection(args.identity) as client, client.open_sftp() as sftp:
        for relative, file, digest in assets:
            upload_asset(sftp, relative, file, digest)
            verify_https(relative, digest)
        if read_active(name) != active:
            raise ValueError("Der öffentliche Katalog hat sich während des Uploads geändert.")
        temporary = "/public/." + name + ".upload-" + uuid4().hex
        try:
            with sftp.open(temporary, "x+b") as target:
                target.write(envelope)
            sftp.chmod(temporary, 0o644)
            sftp.posix_rename(temporary, "/public/" + name)
        finally:
            try:
                sftp.remove(temporary)
            except FileNotFoundError:
                pass
    verify_https(name, hashlib.sha256(envelope).hexdigest())
    print(f"{name} und {len(assets)} Dateien wurden über HTTPS geprüft.")


if __name__ == "__main__":
    main()
