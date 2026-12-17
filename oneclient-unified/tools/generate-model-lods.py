"""Deterministic, bounded OBJ vertex clustering for distant bundled cosmetics."""
import hashlib, json, math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def simplify_obj(source, grid=128, uv_grid=128, ignore_normals=False):
    positions, uv, normals, triangles = [], [], [], []
    material = ''
    def index(raw, values):
        value = int(raw); value = len(values) + value if value < 0 else value - 1
        if not 0 <= value < len(values): raise ValueError('OBJ index outside its source array')
        return value
    def vector(fields, count):
        result = tuple(float(value) for value in fields[1:count+1])
        if len(result) != count or not all(math.isfinite(value) for value in result): raise ValueError('Invalid OBJ vector')
        return result
    for line in source.decode('utf-8-sig').splitlines():
        fields = line.strip().split()
        if not fields or fields[0].startswith('#'): continue
        if fields[0] == 'v': positions.append(vector(fields, 3))
        elif fields[0] == 'vt': uv.append(vector(fields, 2))
        elif fields[0] == 'vn' and not ignore_normals: normals.append(vector(fields, 3))
        elif fields[0] == 'usemtl': material = ' '.join(fields[1:])
        elif fields[0] == 'f':
            if not 3 <= len(fields)-1 <= 256: raise ValueError('OBJ polygon budget')
            face = []
            for corner in fields[1:]:
                refs = corner.split('/')
                face.append((index(refs[0], positions), index(refs[1], uv) if len(refs)>1 and refs[1] else None, index(refs[2], normals) if not ignore_normals and len(refs)>2 and refs[2] else None))
            triangles.extend((material, (face[0], face[i], face[i+1])) for i in range(1, len(face)-1))
        if len(positions) > 300000 or len(triangles) > 100000: raise ValueError('OBJ model budget')
    if not positions or not triangles: raise ValueError('Empty OBJ')
    minimum = tuple(min(point[i] for point in positions) for i in range(3))
    maximum = tuple(max(point[i] for point in positions) for i in range(3))
    diagonal = math.dist(minimum, maximum)
    if diagonal == 0: raise ValueError('Zero-size OBJ')
    cell = diagonal / grid
    groups, keys, mapped = [], {}, []
    for material, corners in triangles:
        a,b,c = (positions[corner[0]] for corner in corners)
        ab = tuple(b[i]-a[i] for i in range(3)); ac = tuple(c[i]-a[i] for i in range(3))
        normal = (ab[1]*ac[2]-ab[2]*ac[1], ab[2]*ac[0]-ab[0]*ac[2], ab[0]*ac[1]-ab[1]*ac[0])
        length = math.sqrt(sum(value*value for value in normal))
        if length == 0: continue
        normal = tuple(value/length for value in normal)
        refs = []
        for position_id, uv_id, normal_id in corners:
            point = positions[position_id]; tex = uv[uv_id] if uv_id is not None else (.5,.5)
            n = normals[normal_id] if normal_id is not None else normal
            edge = tuple(-1 if point[i] == minimum[i] else 1 if point[i] == maximum[i] else 0 for i in range(3))
            key = (material, edge, tuple(math.floor((point[i]-minimum[i])/cell) for i in range(3)), tuple(round(value*uv_grid) for value in tex), tuple(round(value*8) for value in n))
            slot = keys.get(key)
            if slot is None:
                slot = len(groups); keys[key] = slot; groups.append({'sum':[0.]*5, 'count':0, 'normal':n, 'original':[]})
            group = groups[slot]; group['count'] += 1
            for i,value in enumerate(point+tex): group['sum'][i] += value
            group['original'].append(point); refs.append(slot)
        mapped.append((material, tuple(refs)))
    vertices = [tuple(value/group['count'] for value in group['sum']) for group in groups]
    result, seen = [], set()
    for material, refs in mapped:
        if len(set(refs)) < 3: continue
        a,b,c = (vertices[ref][:3] for ref in refs)
        ab = tuple(b[i]-a[i] for i in range(3)); ac = tuple(c[i]-a[i] for i in range(3))
        cross = (ab[1]*ac[2]-ab[2]*ac[1], ab[2]*ac[0]-ab[0]*ac[2], ab[0]*ac[1]-ab[1]*ac[0])
        if sum(value*value for value in cross) < diagonal**4 * 1e-20: continue
        canonical = min(refs, refs[1:]+refs[:1], refs[2:]+refs[:2])
        if (material, canonical) in seen: continue
        seen.add((material, canonical)); result.append((material, refs))
    error = max(math.dist(vertices[i][:3], point) for i,group in enumerate(groups) for point in group['original'])
    assert error <= cell * math.sqrt(3) + 1e-9
    stats = {'sourceTriangles':len(triangles), 'triangles':len(result), 'maxVertexDisplacement':error, 'bound':cell*math.sqrt(3), 'reduced':0 < len(result) < len(triangles)}
    if not stats['reduced']: return source, stats
    text = ['# Generated distant cosmetic LOD; source model and atlas remain authoritative.']
    for point in vertices: text.append('v '+' '.join(format(value,'.9g') for value in point[:3]))
    for point in vertices: text.append('vt '+' '.join(format(value,'.9g') for value in point[3:]))
    for group in groups: text.append('vn '+' '.join(format(value,'.9g') for value in group['normal']))
    active = None
    for material, refs in result:
        if material != active and material: text.append('usemtl '+material)
        active = material
        text.append('f '+' '.join(f'{ref+1}/{ref+1}/{ref+1}' for ref in refs))
    return ('\n'.join(text)+'\n').encode(), stats

def main():
    resources = ROOT.parent/'integrations/titans/src/main/resources/assets/adin'
    destination = ROOT/'build/generated-lods'
    destination.resolve().relative_to((ROOT/'build').resolve())
    retained = set()
    rows = []
    # These are the imported categories with distance-aware renderer adapters.
    sources = sorted((resources/'models/wardrobe/hats').rglob('*.obj')) + sorted((resources/'models/cosmetic/shield').glob('*.obj'))
    for source in sources:
        raw = source.read_bytes(); relative = source.relative_to(resources/'models')
        for tier,grid in [(1,128),(2,64)]:
            target = destination/'assets/adin/models/lod'/str(tier)/relative
            try: encoded, stats = simplify_obj(raw, grid, grid, relative.parts[0] == 'wardrobe')
            except ValueError as invalid:
                # Models with unsupported export metadata keep their existing full-resolution loader.
                if target.exists(): target.unlink()
                rows.append({'source':str(relative).replace('\\','/'), 'tier':tier, 'reduced':False, 'fallback':str(invalid)})
                continue
            if stats['reduced']:
                target.parent.mkdir(parents=True,exist_ok=True); target.write_bytes(encoded)
                retained.add(target.resolve())
            elif target.exists(): target.unlink()
            rows.append({'source':str(relative).replace('\\','/'), 'sourceSha256':hashlib.sha256(raw).hexdigest(), 'tier':tier, **stats})
    for stale in destination.rglob('*.obj'):
        stale.resolve().relative_to(destination.resolve())
        if stale.resolve() not in retained: stale.unlink()
    manifest = destination/'assets/adin/models/lod/catalog.json'; manifest.parent.mkdir(parents=True,exist_ok=True)
    manifest.write_text(json.dumps({'format':1,'method':'bounded-vertex-clustering-v1','models':rows},sort_keys=True,separators=(',',':'))+'\n')
    print(f"Generated {sum(row['reduced'] for row in rows)} useful tiers from {len(sources)} bundled OBJ models")

if __name__ == '__main__': main()
