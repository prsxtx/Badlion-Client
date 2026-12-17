"""Add the private-sync module to the existing service COPY instruction."""

import json
import re
import sys
from pathlib import Path


def add_private_sync(dockerfile):
    lines = dockerfile.splitlines(keepends=True)
    changes = []
    for index, line in enumerate(lines):
        if b"server.mjs" not in line or b"premium.mjs" not in line:
            continue
        copy = re.fullmatch(
            rb"([ \t]*COPY[ \t]+)((?:--[^ \t]+[ \t]+)+)(.*?)(\r?\n)?",
            line,
            re.IGNORECASE,
        )
        if not copy:
            continue
        command, flags, arguments, ending = copy.groups()
        if not any(flag.startswith(b"--chown=") for flag in flags.split()):
            continue
        json_form = arguments.startswith(b"[")
        if json_form:
            paths = json.loads(arguments)
            if not isinstance(paths, list) or not all(isinstance(item, str) for item in paths):
                raise ValueError("Invalid JSON COPY instruction in the live Dockerfile")
            paths = [item.encode() for item in paths]
        else:
            paths = arguments.split()
        sources = [item[2:] if item.startswith(b"./") else item for item in paths[:-1]]
        if b"server.mjs" not in sources or b"premium.mjs" not in sources:
            continue
        if sources.count(b"server.mjs") != 1 or b"private-sync.mjs" in sources:
            raise ValueError("Unexpected cosmetics sources in the live Dockerfile")
        source = sources.index(b"server.mjs")
        module = paths[source][:-len(b"server.mjs")] + b"private-sync.mjs"
        if json_form:
            paths.insert(source + 1, module)
            patched = json.dumps([item.decode() for item in paths]).encode()
        else:
            stop = list(re.finditer(rb"\S+", arguments))[source].end()
            patched = arguments[:stop] + b" " + module + arguments[stop:]
        changes.append((index, command + flags + patched + (ending or b"")))

    if len(changes) != 1:
        raise ValueError("Expected one owned COPY instruction for server.mjs and premium.mjs in the live Dockerfile")
    index, lines[index] = changes[0]
    return b"".join(lines)


if __name__ == "__main__":
    try:
        sys.stdout.buffer.write(add_private_sync(Path(sys.argv[1]).read_bytes()))
    except (OSError, ValueError) as error:
        raise SystemExit(f"{error}. No service files were changed.") from None
