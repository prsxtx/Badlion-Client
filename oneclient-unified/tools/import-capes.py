"""Convert local cape atlases to the PNGs used by the shared cosmetics renderer."""

from collections import Counter
from concurrent.futures import ProcessPoolExecutor
import colorsys
import hashlib
import json
from pathlib import Path
import re
import shutil
import statistics
import sys

from PIL import Image


WORKSPACE = Path(__file__).resolve().parents[2]
TITANS = WORKSPACE / "integrations/titans/src"
ASSETS = TITANS / "main/resources/assets/adin"
CLIENT_CATALOG = ASSETS / "capes/catalog.json"
SERVICE_CATALOG = TITANS / "service/cosmetics/catalog.json"
TEXTURES = "textures/cape/collections"
SOURCE_NAME = re.compile(r"cloak_(\d+)(?:-(\d+))?\.avif", re.IGNORECASE)
HUES = (
    "Crimson", "Amber", "Gold", "Lime", "Emerald", "Jade",
    "Turquoise", "Azure", "Cobalt", "Indigo", "Violet", "Magenta",
)


def sha256(file):
    return hashlib.sha256(file.read_bytes()).hexdigest()


def json_data(file):
    return json.loads(file.read_text(encoding="utf-8"))


def write_json(file, data):
    temporary = file.with_suffix(".json.building")
    temporary.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary.replace(file)


def atlas_layout(width, height):
    if width == 2 * height and width % 64 == 0:
        return "vanilla_64x32", 64, 32, width // 64
    scale = round(width / 22)
    if scale >= 1 and abs(width - 22 * scale) <= 3 and abs(height - 23 * scale) <= 3:
        return "compact_22x23", 22, 23, scale
    return None


def name_motif(frame, units):
    step = frame.width // units
    face = frame.crop((step, step, 11 * step, 17 * step)).resize((32, 48), Image.Resampling.BILINEAR)
    pixels = face.get_flattened_data()
    visible = [pixel for pixel in pixels if pixel[3] >= 32]
    if len(visible) < 20:
        return None
    palette = Counter()
    lightness = []
    for red, green, blue, alpha in visible:
        hue, saturation, value = colorsys.rgb_to_hsv(red / 255, green / 255, blue / 255)
        lightness.append((.2126 * red + .7152 * green + .0722 * blue) / 255)
        if saturation >= .28 and value >= .22:
            palette[HUES[round(12 * hue) % 12]] += saturation * value * alpha / 255
    level = statistics.mean(lightness)
    if palette and sum(palette.values()) >= len(visible) * .06:
        colors = palette.most_common(2)
        color = colors[0][0]
        if len(colors) == 2 and colors[1][1] >= colors[0][1] * .56:
            color += " & " + colors[1][0]
    else:
        color = "Obsidian" if level < .21 else "Graphite" if level < .43 else "Silver" if level < .7 else "Ivory"

    row_luma = [statistics.mean(sum(rgb[:3]) / 765 for rgb in pixels[i:i + 32]) for i in range(0, len(pixels), 32)]
    col_luma = [statistics.mean(sum(rgb[:3]) / 765 for rgb in pixels[i::32]) for i in range(32)]
    row_range = max(row_luma) - min(row_luma)
    col_range = max(col_luma) - min(col_luma)
    contrast = statistics.pstdev(lightness)
    if len(visible) < len(pixels) * .60:
        design = "Silhouette"
    elif row_range > .2 and row_range > 1.8 * col_range:
        design = "Bands"
    elif col_range > .2 and col_range > 1.8 * row_range:
        design = "Ribbons"
    elif len(palette) >= 5 and contrast > .14:
        design = "Mosaic"
    elif contrast > .23:
        design = "Emblem"
    elif level < .24:
        design = "Midnight"
    elif contrast < .09:
        design = "Haze"
    else:
        design = "Glow"
    return color + " " + design


def convert(job):
    source, folder, cape_id, checksum, stage = job
    with Image.open(source) as image:
        layout = atlas_layout(*image.size)
        if layout is None:
            return "unsupported atlas", tuple(image.size)
        layout_name, units_x, units_y, scale = layout
        if image.n_frames > 120 or image.width * image.height > 16_777_216:
            return "oversized texture", tuple(image.size)
        # The renderer expands compact capes to 352 x 368. Smaller atlas inputs
        # reduce download and decode costs for long animations.
        scale = min(scale, 8 if image.n_frames > 1 else 16)
        size = (units_x * scale, units_y * scale)
        durations, paths, signatures = [], [], []
        label = None
        for index in range(image.n_frames):
            image.seek(index)
            frame = image.convert("RGBA").resize(size, Image.Resampling.LANCZOS)
            durations.append(image.info.get("duration", 0))
            if label is None:
                label = name_motif(frame, units_x)
            data = frame.tobytes()
            signatures.append(hashlib.sha256(data).digest())
            if index == 0:
                destination = stage / cape_id
                destination.mkdir(parents=True, exist_ok=True)
            name = f"{index:03d}.png"
            frame.quantize(colors=256, method=Image.Quantize.FASTOCTREE).save(destination / name, compress_level=6)
            paths.append(f"adin:{TEXTURES}/{cape_id}/{name}")
        if label is None:
            return "empty cape front", tuple(image.size)
        if all(item == signatures[0] for item in signatures):
            paths = paths[:1]
        total = sum(durations)
        fps = min(60, max(1, round(1000 * image.n_frames / total))) if len(paths) > 1 and total > 0 else 10
        fingerprint = hashlib.sha256(b"".join(signatures if len(paths) > 1 else signatures[:1])).hexdigest()
        return "ok", {
            "id": "collection/" + cape_id, "label": label, "sourceFolder": folder,
            "sourceSha256": checksum, "layout": layout_name, "fps": fps,
            "frames": paths, "fingerprint": fingerprint,
        }


def import_capes(source, stage):
    client = json_data(CLIENT_CATALOG)
    service = json_data(SERVICE_CATALOG)
    known_names = {item["label"].casefold() for item in client["capes"]}
    known_ids = set(service["capes"]) | {item["id"] for item in client["capes"]}
    known_sources = {item["sourceSha256"] for item in client["capes"] if "sourceSha256" in item}
    fingerprints = {item["fingerprint"] for item in client["capes"] if "fingerprint" in item}
    old_folders = {str(item["sourceFolder"]) for item in client["capes"] if "sourceFolder" in item and "sourceSha256" not in item}
    models = {path.parent for path in source.rglob("*") if path.suffix.lower() in {".obj", ".md5mesh"}}
    candidates = []
    for file in source.rglob("*.avif"):
        match = SOURCE_NAME.fullmatch(file.name)
        if match:
            candidates.append((int(match[1]), int(match[2] or 0), file))
    candidates.sort(key=lambda item: (item[0], item[1], len(item[2].relative_to(source).parts) == 1, item[2].as_posix()))
    skipped = Counter()
    examples = {}
    hashes = set(known_sources)
    for number, variant, file in candidates:
        if not variant and str(number) in old_folders:
            hashes.add(sha256(file))
    jobs = []
    for number, variant, file in candidates:
        checksum = sha256(file)
        if file.parent in models:
            skipped["requires original model"] += 1
            continue
        if checksum in hashes:
            skipped["already imported or identical source"] += 1
            continue
        hashes.add(checksum)
        source_key = str(number) if not variant else f"{number}-{variant}"
        cape_id = "imported_" + source_key.replace("-", "_")
        if f"collection/{cape_id}" in known_ids:
            cape_id += "_" + checksum[:8]
        known_ids.add("collection/" + cape_id)
        jobs.append((file, source_key, cape_id, checksum, stage / "frames"))

    additions = []
    labels = Counter()
    print(f"Decoding {len(jobs)} unique candidate capes.", flush=True)
    with ProcessPoolExecutor(max_workers=6) as workers:
        for index, (job, result) in enumerate(zip(jobs, workers.map(convert, jobs, chunksize=3)), 1):
            status, value = result
            if status != "ok":
                skipped[status] += 1
                examples.setdefault(status, [])
                if len(examples[status]) < 12:
                    examples[status].append([job[0].relative_to(source).as_posix(), value])
                continue
            if value["fingerprint"] in fingerprints:
                skipped["identical decoded cape"] += 1
                continue
            fingerprints.add(value["fingerprint"])
            additions.append(value)
            labels[value["label"].casefold()] += 1
            if index % 100 == 0:
                print(f"Decoded {index}/{len(jobs)} cape files.", flush=True)

    texture_root = ASSETS / TEXTURES
    for item in additions:
        original_label = item["label"]
        if labels[original_label.casefold()] > 1 or original_label.casefold() in known_names:
            item["label"] += f' {item["sourceFolder"]}'
        if item["label"].casefold() in known_names:
            item["label"] += f' ({item["sourceSha256"][:4]})'
        known_names.add(item["label"].casefold())
        cape_id = item["id"].split("/", 1)[1]
        target = texture_root / cape_id
        target.mkdir(exist_ok=True)
        for resource in item["frames"]:
            name = resource.rsplit("/", 1)[1]
            shutil.copyfile(stage / "frames" / cape_id / name, target / name)
    client["capes"].extend(additions)
    service["capes"].extend(item["id"] for item in additions)
    write_json(CLIENT_CATALOG, client)
    write_json(SERVICE_CATALOG, service)
    report = {
        "source": str(source), "added": len(additions),
        "animated": sum(len(item["frames"]) > 1 for item in additions),
        "frames": sum(len(item["frames"]) for item in additions),
        "skipped": dict(skipped), "examples": examples, "capes": additions,
    }
    write_json(stage / "import.json", report)
    print(json.dumps({key: value for key, value in report.items() if key not in {"source", "capes"}}, ensure_ascii=False))


if __name__ == "__main__":
    raw_source = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2]).resolve()
    output.mkdir(parents=True, exist_ok=True)
    import_capes(raw_source, output)
