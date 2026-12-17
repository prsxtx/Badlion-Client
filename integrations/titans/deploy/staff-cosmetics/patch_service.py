"""Apply reviewed exact-context hunks and preserve unrelated live settings."""
import json
from pathlib import Path
import sys

def patch_server(source, patches):
    for patch in patches:
        old, new = patch['old'], patch['new']
        if source.count(old) != 1:
            raise ValueError('Live service differs from the reviewed baseline; no update applied.')
        source = source.replace(old, new, 1)
    return source

def patch_docker(source):
    if 'staff-cosmetics.mjs' in source or 'STAFF_COSMETICS_DIR' in source:
        raise ValueError('Private cosmetics already configured; review the existing deployment.')
    anchor = 'WORKDIR /app\n'
    if source.count(anchor) != 1:
        raise ValueError('Unexpected service Dockerfile')
    return source.replace(anchor, anchor + 'COPY --chown=node:node staff-cosmetics.mjs ./\nCOPY --chown=node:node staff-art ./staff-art\nENV STAFF_COSMETICS_DIR=/app/staff-art\n', 1)

def main(target, destination):
    root = Path(__file__).parent
    target, destination = Path(target), Path(destination)
    destination.mkdir(parents=True, exist_ok=True)
    for name, patch in [('server.mjs', lambda text: patch_server(text, json.loads((root/'patches.json').read_text(encoding='utf-8')))), ('Dockerfile', patch_docker)]:
        path = target/name
        if path.is_symlink() or not path.is_file() or path.stat().st_size > 4_000_000:
            raise ValueError('Unexpected service source')
        (destination/name).write_text(patch(path.read_text(encoding='utf-8')), encoding='utf-8')

if __name__ == '__main__':
    main(*sys.argv[1:])
