"""Create bounded raw-ZIP copy/range plans; clients still verify the complete target.

No patch executables or decompression are involved. A range is read from the exact
new JAR URL; a copy reads an already cached, SHA-256 verified previous JAR.
"""
import argparse, hashlib, json, zipfile
from pathlib import Path

MAX_BLOCK = 4 * 1024 * 1024

def hashes(path):
    sha1, sha256 = hashlib.sha1(), hashlib.sha256()
    with path.open('rb') as stream:
        while chunk := stream.read(MAX_BLOCK):
            sha1.update(chunk); sha256.update(chunk)
    return sha1.hexdigest(), sha256.hexdigest()

def records(path):
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
        if len({entry.filename for entry in entries}) != len(entries):
            raise ValueError('Duplicate ZIP names are not supported')
        return {entry.filename: (entry.header_offset,
                (entries[index + 1].header_offset if index + 1 < len(entries) else archive.start_dir) - entry.header_offset)
                for index, entry in enumerate(entries)}, archive.start_dir

def build_plan(base, target):
    old, _ = records(base); new, central = records(target)
    operations = []
    def append(kind, offset, length):
        while length:
            if operations and operations[-1]['kind'] == kind and operations[-1]['offset'] + operations[-1]['length'] == offset and operations[-1]['length'] < MAX_BLOCK:
                take = min(length, MAX_BLOCK - operations[-1]['length']); operations[-1]['length'] += take
            else:
                take = min(length, MAX_BLOCK); operations.append({'kind': kind, 'offset': offset, 'length': take})
            offset += take; length -= take
    with base.open('rb') as source, target.open('rb') as current:
        if new and next(iter(new.values()))[0] != 0:
            raise ValueError('Prefixed ZIP archives are not supported')
        for name, (offset, length) in new.items():
            previous = old.get(name); same = previous is not None and previous[1] == length
            if same:
                source.seek(previous[0]); current.seek(offset); remaining = length
                while remaining:
                    take = min(remaining, MAX_BLOCK)
                    if source.read(take) != current.read(take): same = False; break
                    remaining -= take
            append('copy' if same else 'range', previous[0] if same else offset, length)
        append('range', central, target.stat().st_size - central)
        for operation in operations:
            stream = source if operation['kind'] == 'copy' else current
            stream.seek(operation['offset']); block = stream.read(operation['length'])
            assert len(block) == operation['length']
            operation['sha256'] = hashlib.sha256(block).hexdigest()
    source_sha1, source_sha256 = hashes(base); target_sha1, target_sha256 = hashes(target)
    return {'format': 1, 'sourceSha1': source_sha1, 'sourceSha256': source_sha256,
            'sourceSize': base.stat().st_size, 'targetSha1': target_sha1, 'targetSha256': target_sha256,
            'targetSize': target.stat().st_size, 'operations': operations}

def verify_plan(plan, base, target):
    """Reconstruct into hash streams without writing a second half-gigabyte JAR."""
    sha1, sha256, total = hashlib.sha1(), hashlib.sha256(), 0
    with base.open('rb') as previous, target.open('rb') as current:
        for operation in plan['operations']:
            stream = previous if operation['kind'] == 'copy' else current
            stream.seek(operation['offset']); block = stream.read(operation['length'])
            if len(block) != operation['length'] or hashlib.sha256(block).hexdigest() != operation['sha256']:
                raise ValueError('Delta instruction does not match the reviewed input bytes')
            sha1.update(block); sha256.update(block); total += len(block)
    if total != plan['targetSize'] or sha1.hexdigest() != plan['targetSha1'] or sha256.hexdigest() != plan['targetSha256']:
        raise ValueError('Reconstructed delta does not match the complete target')

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base', required=True, type=Path)
    parser.add_argument('--target', required=True, type=Path)
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    if args.output.resolve() in (args.base.resolve(), args.target.resolve()): raise ValueError('Output must be a new sidecar')
    plan = build_plan(args.base, args.target)
    verify_plan(plan, args.base, args.target)
    reused = sum(operation['length'] for operation in plan['operations'] if operation['kind'] == 'copy')
    if reused < plan['targetSize'] // 10: raise ValueError('Reuse is below 10%; publish the full download only')
    encoded = (json.dumps(plan, separators=(',', ':')) + '\n').encode()
    assert len(encoded) <= 8 * 1024 * 1024 and len(plan['operations']) <= 65536
    args.output.parent.mkdir(parents=True, exist_ok=True); args.output.write_bytes(encoded)
    print(json.dumps({'targetSha256': plan['targetSha256'], 'reusedBytes': reused,
                     'downloadBytes': plan['targetSize'] - reused, 'planBytes': len(encoded), 'reconstructionVerified': True, 'published': False}))

if __name__ == '__main__': main()
