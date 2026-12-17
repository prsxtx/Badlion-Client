"""Prepare additive patches without replacing unrelated live service changes."""
import json
from pathlib import Path
import re
import sys


def patch_server(source):
    if "from './launcher-social.mjs'" in source:
        if 'launcherSocial.attach(server)' not in source or "'launcherChat'" not in source:
            raise ValueError('An incomplete chat integration is already present; review it first.')
        return source
    def once(old, new):
        nonlocal source
        if source.count(old) != 1:
            raise ValueError('The expected service interface is not unique: ' + old[:75])
        source = source.replace(old, new, 1)
    once("import http from 'node:http';", "import http from 'node:http';\nimport { createLauncherSocial, ChatError } from './launcher-social.mjs';")
    factory = next((line for line in source.splitlines() if line.startswith('export async function createService(')), None)
    if not factory or not factory.endswith('{'):
        raise ValueError('The service factory cannot be patched safely.')
    once(factory + '\n', factory + "\n  const launcherSocial = await createLauncherSocial({ file: file ? resolve(dirname(file), 'launcher-social.json') : null, now, verifySession, readJson: json, send });\n")
    health = [line for line in source.splitlines() if "request.url === '/health'" in line]
    if len(health) != 1 or not re.search(r'version:\s*16\b', health[0]) or "'hatPositions'" not in health[0]:
        raise ValueError('Expected the running v16 service with hat positions.')
    updated = re.sub(r'version:\s*16\b', 'version: 17', health[0]).replace("'hatPositions'", "'hatPositions', 'launcherChat'")
    once(health[0], updated + '\n      if (await launcherSocial.route(request, response)) return;')
    once('    } catch (error) {\n', "    } catch (error) {\n      if (error instanceof ChatError) {\n        if (!response.headersSent) send(response, error.status, { error: error.message });\n        else response.end();\n        return;\n      }\n")
    returned = [line for line in source.splitlines() if line.startswith('  return { server, flush:')]
    if len(returned) != 1 or returned[0].count('premium.flush()') != 1:
        raise ValueError('The service persistence interface cannot be patched safely.')
    once(returned[0], '  launcherSocial.attach(server);\n' + returned[0].replace('premium.flush()', 'premium.flush(),launcherSocial.flush()'))
    return source


def patch_docker(source):
    if 'launcher-social.mjs' in source:
        if 'npm ci --omit=dev --ignore-scripts' not in source:
            raise ValueError('An incomplete Docker integration is already present.')
        return source
    lines = source.splitlines(keepends=True)
    found = [index for index, line in enumerate(lines) if line.startswith('COPY ') and 'package.json' in line and 'server.mjs' in line]
    if len(found) != 1 or not lines[found[0]].rstrip().endswith('./'):
        raise ValueError('The Dockerfile does not have the expected service COPY instruction.')
    index = found[0]
    lines[index] = lines[index].rstrip()[:-2] + 'package-lock.json launcher-social.mjs ./\nRUN npm ci --omit=dev --ignore-scripts\n'
    return ''.join(lines)


def main(target, destination):
    target, destination = Path(target), Path(destination)
    package = Path(__file__).parent / 'package'
    for name in ['server.mjs', 'Dockerfile', 'package.json']:
        path = target / name
        if not path.is_file() or path.is_symlink() or path.stat().st_size > 4_000_000:
            raise ValueError('Unexpected live service file: ' + name)
    metadata = json.loads((target / 'package.json').read_text())
    if set(metadata.get('dependencies', {})) - {'ws'}:
        raise ValueError('The live service has additional dependencies; review its lockfile first.')
    metadata.setdefault('dependencies', {})['ws'] = '8.23.0'
    lock = json.loads((package / 'package-lock.json').read_text())
    lock['name'], lock['version'] = metadata['name'], metadata['version']
    lock['packages']['']['name'], lock['packages']['']['version'] = metadata['name'], metadata['version']
    prepared = {
        'server.mjs': patch_server((target / 'server.mjs').read_text()),
        'Dockerfile': patch_docker((target / 'Dockerfile').read_text()),
        'package.json': json.dumps(metadata, indent=2) + '\n',
        'package-lock.json': json.dumps(lock, indent=2) + '\n',
    }
    destination.mkdir(parents=True, exist_ok=True)
    for name, value in prepared.items():
        (destination / name).write_text(value, encoding='utf-8')


if __name__ == '__main__':
    main(*sys.argv[1:])
