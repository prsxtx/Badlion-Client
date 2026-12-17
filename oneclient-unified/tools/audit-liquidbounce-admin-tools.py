"""Record the actual upstream sources and their local dependency closure before porting.

This is a source audit, not a compatibility or runtime-success assertion.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path


MODULES = {
    "AutoTool": "world/ModuleAutoTool.kt",
    "FastBreak": "world/ModuleFastBreak.kt",
    "Scaffold": "world/scaffold/ModuleScaffold.kt",
    "Backtrack": "combat/backtrack/ModuleBacktrack.kt",
    "TickBase": "combat/ModuleTickBase.kt",
    "TpAura": "combat/tpaura/ModuleTpAura.kt",
    "TriggerBot": "combat/autoclicker/ModuleTriggerBot.kt",
    "Aimbot": "combat/ModuleAimbot.kt",
}


def audit(source, destination):
    source = source.resolve(strict=True)
    roots = [source / "src/main/kotlin", source / "src/main/java"]
    units = {}
    for root in roots:
        if not root.exists():
            continue
        for path in sorted(root.rglob("*")):
            if path.suffix not in (".kt", ".java"):
                continue
            text = path.read_text(encoding="utf-8")
            package = re.search(r"^package\s+([\w.]+)", text, re.M)
            if not package:
                continue
            names = {path.stem}
            names.update(re.findall(r"^\s*(?:(?:private|internal|public|sealed|data|enum|abstract|open|value|expect|actual)\s+)*(?:class|object|interface|typealias)\s+(\w+)", text, re.M))
            names.update(re.findall(r"^\s*(?:(?:private|internal|public|inline|suspend|tailrec|operator|infix|const|lateinit|override)\s+)*(?:fun|val|var)\s+(?:<[^>]*>\s*)?(?:[\w<>?.]+\.)?(\w+)\s*(?:[(:=]|by\b|$)", text, re.M))
            for name in names:
                units.setdefault(package[1] + "." + name, set()).add(path)

    def resolve(imported):
        name = imported
        while name:
            if name in units:
                return units[name]
            name = name.rpartition(".")[0]
        return set()

    def record(path):
        raw = path.read_bytes()
        text = raw.decode("utf-8")
        imports = re.findall(r"^import\s+(?:static\s+)?([\w.*]+)", text, re.M)
        return {
            "path": path.relative_to(source).as_posix(),
            "sha256": hashlib.sha256(raw).hexdigest(),
            "lines": len(text.splitlines()),
            "imports": imports,
        }

    result = {"upstream": str(source), "edition": "nextgen", "version": "0.43.0",
              "minecraftPredicate": ">26.2 <26.4", "license": "GPL-3.0-or-later",
              "status": "source-audit-only", "modules": []}
    base = roots[0] / "net/ccbluex/liquidbounce/features/module/modules"
    for name, relative in MODULES.items():
        entry = base / relative
        todo, visited, unresolved = [entry], set(), set()
        while todo:
            path = todo.pop()
            if path in visited:
                continue
            visited.add(path)
            for imported in record(path)["imports"]:
                if not imported.startswith("net.ccbluex."):
                    continue
                resolved = resolve(imported)
                if not resolved:
                    unresolved.add(imported)
                todo.extend(resolved - visited)
        unit = record(entry)
        text = entry.read_text(encoding="utf-8")
        unit.update({"name": name,
                     "declaredOptions": [{"line": index, "name": match[1], "declaration": line.strip()}
                         for index, line in enumerate(text.splitlines(), 1)
                         if (match := re.search(r'\b(?:boolean|float|int|floatRange|intRange|percentageChance|enumChoice|multiEnumChoice|choices|modes|blocks)\s*(?:<[^>]*>)?\s*\(\s*(?:this,\s*)?"([^"]+)"', line))],
                     "localImportClosure": sorted(record(path)["path"] for path in visited),
                     "closureLines": sum(record(path)["lines"] for path in visited),
                     "unresolvedCcbluexImports": sorted(unresolved)})
        result["modules"].append(unit)
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for unit in result["modules"]:
        print(f'{unit["name"]}: {unit["lines"]} lines; {len(unit["localImportClosure"])} local units; '
              f'{unit["closureLines"]} dependency lines; {len(unit["unresolvedCcbluexImports"])} external/unresolved imports')


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    audit(args.source, args.destination)
