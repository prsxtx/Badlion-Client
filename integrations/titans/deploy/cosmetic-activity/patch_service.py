"""Apply the activity integration while preserving live service customizations."""
from pathlib import Path
import re
import sys


def patch_server(source, reference):
    if "from './cosmetic-activity.mjs'" in source:
        if "'/v1/cosmetic-activity'" not in source or 'cosmeticActivity.publish(id)' not in source:
            raise ValueError('Incomplete cosmetic activity integration requires review.')
        return source

    def once(old, new):
        nonlocal source
        if source.count(old) != 1:
            raise ValueError('Cannot locate the expected integration point: ' + old[:70])
        source = source.replace(old, new, 1)

    once("import http from 'node:http';", "import http from 'node:http';\nimport { createCosmeticActivity } from './cosmetic-activity.mjs';")
    anchor = '  function cleanup() {\n'
    once(anchor, "  const cosmeticActivity = createCosmeticActivity({ now, readProfile: id => publicProfile(id, profiles.get(id)) });\n" + anchor + '    cosmeticActivity.prune();\n')
    health = [line for line in source.splitlines() if "request.url === '/health'" in line]
    if len(health) != 1 or "'launcherChat'" not in health[0]:
        raise ValueError('Expected the chat-enabled service.')
    updated = re.sub(r'version:\s*17\b', 'version: 18', health[0])
    if updated == health[0]:
        raise ValueError('Expected service version 17.')
    once(health[0], updated.replace("'launcherChat'", "'launcherChat', 'cosmeticActivity'"))
    for method in ['PUT', 'DELETE']:
        start = source.index(f"      if (request.url === '/v1/profile' && request.method === '{method}') {{")
        end = source.index('      if (request.url === ', start + 1)
        block = source[start:end]
        needle = '        return send(response, 200, { ok: true });'
        if block.count(needle) != 1:
            raise ValueError('Unexpected profile mutation handler.')
        once(block, block.replace(needle, '        cosmeticActivity.publish(id);\n' + needle))
    start = reference.index("      if (request.url === '/v1/cosmetic-activity'")
    end = reference.index("      if (request.url === '/v1/profiles'", start)
    once("      if (request.url === '/v1/profiles'", reference[start:end] + "      if (request.url === '/v1/profiles'")
    once("  server.on('close', () => clearInterval(timer));", "  server.on('close', () => { clearInterval(timer); cosmeticActivity.close(); });")
    return source


def patch_docker(source):
    if 'cosmetic-activity.mjs' in source:
        return source
    lines = source.splitlines(keepends=True)
    targets = [i for i, line in enumerate(lines) if line.startswith('COPY ') and 'server.mjs' in line and line.rstrip().endswith('./')]
    if len(targets) != 1:
        raise ValueError('Expected a service COPY instruction.')
    i = targets[0]
    lines[i] = lines[i].rstrip()[:-2] + 'cosmetic-activity.mjs ./\n'
    return ''.join(lines)


def main(target, destination):
    target, destination = Path(target), Path(destination)
    reference = (Path(__file__).parent / 'package/server.mjs').read_text()
    destination.mkdir(parents=True, exist_ok=True)
    for name, patch in [('server.mjs', lambda value: patch_server(value, reference)), ('Dockerfile', patch_docker)]:
        path = target / name
        if path.is_symlink() or not path.is_file() or path.stat().st_size > 4_000_000:
            raise ValueError('Unexpected service file: ' + name)
        (destination / name).write_text(patch(path.read_text()), encoding='utf-8')


if __name__ == '__main__':
    main(*sys.argv[1:])
