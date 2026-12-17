"""Rebuild just the BAC component in each reviewed client for isolated QA."""

import argparse
import copy
import hashlib
import json
import os
from pathlib import Path
import zipfile


ROOT = Path(__file__).resolve().parents[1]
RUNTIME_CLASSES = "org/badlion/anticheat/"
CLIENT_ENTRYPOINT = "org/polyfrost/polyplus/client/serverapi/BadlionIntegrity"
PIN = "META-INF/badlion/bac/release-public.txt"


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def owns_client_class(name):
    return name == f"{CLIENT_ENTRYPOINT}.class" or (
        name.startswith(f"{CLIENT_ENTRYPOINT}$") and name.endswith(".class")
    )


def sources(minecraft, polyplus, runtime):
    with zipfile.ZipFile(polyplus["artifacts"][minecraft][0]) as client:
        classes = {name: client.read(name) for name in client.namelist() if owns_client_class(name)}
    with zipfile.ZipFile(runtime) as integration:
        classes.update({name: integration.read(name) for name in integration.namelist()
                        if name.startswith(RUNTIME_CLASSES) and name.endswith(".class") or name == PIN})
    for required in (f"{CLIENT_ENTRYPOINT}.class", f"{RUNTIME_CLASSES}RuntimeFingerprint.class", PIN):
        if required not in classes:
            raise ValueError(f"Missing compiled BAC entry {required} for {minecraft}")
    return classes


def assemble(baseline, minecraft, output, local_version, classes):
    source = Path(baseline["artifact"])
    if digest(source) != baseline["sha256"]:
        raise ValueError(f"Reviewed client hash changed for {minecraft}")
    expected_suffix = f"-{baseline['version']}.jar"
    if not source.name.endswith(expected_suffix):
        raise ValueError(f"Unexpected reviewed client filename for {minecraft}")
    destination = output / (source.name.removesuffix(expected_suffix) + f"-{local_version}.jar")
    temporary = destination.with_suffix(".jar.partial")
    with zipfile.ZipFile(source) as original, source.open("rb") as raw:
        if len(set(original.namelist())) != len(original.infolist()):
            raise ValueError(f"Duplicate reviewed client entries for {minecraft}")
        metadata = json.loads(original.read("fabric.mod.json"))
        prior = metadata["custom"]["oneclient-unified"]["buildVersion"]
        if prior != baseline["version"] or f"+unified.{prior}." not in metadata["version"]:
            raise ValueError(f"Unexpected client version metadata for {minecraft}")
        metadata["version"] = metadata["version"].replace(f"+unified.{prior}.", f"+unified.{local_version}.", 1)
        metadata["custom"]["oneclient-unified"]["buildVersion"] = local_version
        classes["fabric.mod.json"] = (json.dumps(metadata, indent=2) + "\n").encode()
        infos = original.infolist()
        unchanged = {}
        with zipfile.ZipFile(temporary, "w", zipfile.ZIP_DEFLATED) as result:
            for index, info in enumerate(infos):
                name = info.filename
                if name in classes:
                    result.writestr(copy.copy(info), classes[name])
                    continue
                if owns_client_class(name) or (name.startswith(RUNTIME_CLASSES) and name.endswith(".class")):
                    continue
                end = infos[index + 1].header_offset if index + 1 < len(infos) else original.start_dir
                entry = copy.copy(info)
                entry.header_offset = result.fp.tell()
                raw.seek(info.header_offset)
                remaining = end - info.header_offset
                while remaining:
                    block = raw.read(min(remaining, 4 * 1024 * 1024))
                    if not block:
                        raise ValueError(f"Truncated reviewed client entry {name}")
                    result.fp.write(block)
                    remaining -= len(block)
                result.filelist.append(entry)
                result.NameToInfo[name] = entry
                result.start_dir = result.fp.tell()
                unchanged[name] = (info.CRC, info.compress_size, info.file_size)
            for name in sorted(classes.keys() - original.NameToInfo.keys()):
                result.writestr(name, classes[name])
        with zipfile.ZipFile(temporary) as result:
            for name, data in classes.items():
                if result.read(name) != data:
                    raise ValueError(f"Invalid staged BAC entry {name}")
            preserved = {info.filename: (info.CRC, info.compress_size, info.file_size)
                         for info in result.infolist() if info.filename not in classes}
            if preserved != unchanged:
                raise ValueError(f"Unrelated client content changed for {minecraft}")
    os.replace(temporary, destination)
    print(f"{minecraft}: {destination.name}", flush=True)
    return {"minecraft": minecraft, "artifact": str(destination), "sha256": digest(destination),
            "version": local_version, "baselineSha256": baseline["sha256"], "replacedEntries": sorted(classes)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("client_version")
    args = parser.parse_args()
    if not args.client_version or not all(c.isascii() and (c.isalnum() or c in ".-") for c in args.client_version):
        parser.error("Provide a safe local client version")
    manifest = json.loads(args.baseline.read_text(encoding="utf-8-sig"))
    targets = json.loads((ROOT / "config/versions.json").read_text())
    expected = {target["minecraft"] for target in targets}
    if len(manifest["versions"]) != len(expected) or {row["minecraft"] for row in manifest["versions"]} != expected:
        raise ValueError("Provide the complete reviewed Minecraft client matrix")
    polyplus, = json.loads((ROOT / "build/source-builds-PolyPlus-all.json").read_text())
    if polyplus["status"] != "built":
        raise ValueError("Build PolyPlus successfully for all versions first")
    runtime = ROOT / "build/runtime/oneclient-unified-runtime.jar"
    output = args.output.resolve()
    if any(Path(row["artifact"]).resolve().parent == output for row in manifest["versions"]):
        raise ValueError("Use a separate staging output directory")
    output.mkdir(parents=True, exist_ok=True)
    results = [assemble(row, row["minecraft"], output, args.client_version,
                        sources(row["minecraft"], polyplus, runtime)) for row in manifest["versions"]]
    temporary = output / "artifacts.json.partial"
    temporary.write_text(json.dumps({"published": False, "versions": results}, indent=2) + "\n", encoding="utf-8")
    os.replace(temporary, output / "artifacts.json")


if __name__ == "__main__":
    main()
