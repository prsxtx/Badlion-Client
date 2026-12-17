"""Import an immutable, hashed reference of the requested upstream modules and their modes.

References are deliberately separate from the runtime source set: copying a Kotlin
file is not a tested Minecraft port. No module is advertised by this operation.
"""
import argparse
import hashlib
import json
import shutil
from pathlib import Path

SELECT = (
    "features/module/modules/render/ModuleChams.kt",
    "features/module/modules/render/esp",
    "render/effect/OutlineGlow.kt",
    "render/effect/ShaderStyle.kt",
    "render/effect/StyleChain.kt",
    "render/RenderConfigurables.kt",
    "features/module/modules/world/ModuleAutoTool.kt",
    "features/module/modules/world/ModuleFastBreak.kt",
    "features/module/modules/world/scaffold",
    "features/module/modules/combat/backtrack",
    "features/module/modules/combat/ModuleTickBase.kt",
    "features/module/modules/combat/TickBaseVisuals.kt",
    "features/module/modules/combat/tpaura",
    "features/module/modules/combat/autoclicker/ModuleTriggerBot.kt",
    "features/module/modules/combat/autoclicker/CrosshairAttacker.kt",
    "features/module/modules/combat/ModuleAimbot.kt",
    "utils/clicking",
    "utils/client/SilentHotbar.kt",
    "utils/client/Timer.kt",
    "utils/client/RequestHandler.kt",
    "utils/combat/TargetTracker.kt",
    "utils/aiming",
    "utils/navigation",
    "utils/render/route",
    "utils/network/PositionPacketSeparator.kt",
    "utils/math/geometry",
    "utils/block/targetfinding",
    "utils/block/SwingMode.kt",
    "utils/render/placement",
    "features/module/modules/movement/ModuleSafeWalk.kt",
    "deeplearn/models/ModelWrapper.kt",
    "deeplearn/data/CombatSample.kt",
    "utils/inventory/AnchoredHotbarSwapController.kt",
    "utils/inventory/InventoryValueGroups.kt",
    "utils/inventory/InventoryUtils.kt",
    "utils/inventory/ItemSlot.kt",
    "utils/inventory/Slots.kt",
)


def main(source, destination):
    source = source.resolve(strict=True)
    destination = destination.resolve()
    base = source / "src/main/kotlin/net/ccbluex/liquidbounce"
    chosen = {source / "LICENSE", source / "gradle.properties", source / "gradle/libs.versions.toml"}
    chosen.update((source/'src/main/resources/resources/liquidbounce/models').glob('*.params'))
    chosen.update((source/'src/main/resources/resources/liquidbounce/shaders/effect').rglob('*.*'))
    chosen.add(source/'src/main/resources/resources/liquidbounce/shaders/chams.frag')
    for relative in SELECT:
        path = base / relative
        if path.is_dir():
            chosen.update(path.rglob("*.kt"))
        else:
            if not path.is_file():
                raise FileNotFoundError(path)
            chosen.add(path)
    # Check all destinations before copying. Never overwrite a modified reference.
    for path in chosen:
        target = destination / path.relative_to(source)
        if target.exists() and target.read_bytes() != path.read_bytes():
            raise ValueError(f"Modified reference retained: {target}")
    manifest = {"upstreamVersion": "0.43.0", "edition": "nextgen", "license": "GPL-3.0-or-later",
                "status": "upstream-reference-not-runtime", "files": []}
    for path in sorted(chosen):
        target = destination / path.relative_to(source)
        target.parent.mkdir(parents=True, exist_ok=True)
        if not target.exists():
            shutil.copyfile(path, target)
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if hashlib.sha256(target.read_bytes()).hexdigest() != digest:
            raise ValueError(f"Reference verification failed: {target}")
        manifest["files"].append({"path": path.relative_to(source).as_posix(), "sha256": digest})
    (destination / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Imported and SHA-256 verified {len(chosen)} original source/license/build-reference files.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    main(args.source, args.destination)
