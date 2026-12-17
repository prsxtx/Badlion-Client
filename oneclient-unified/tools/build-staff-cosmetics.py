"""Deterministic UV packing authorized by the user's photo + art choice."""
import hashlib
import json
from pathlib import Path
from PIL import Image, ImageOps, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / 'build/staff-cosmetics'
ASSETS = DEST / 'assets'
ASSETS.mkdir(parents=True, exist_ok=True)

def fit(image, size, margin=0):
    canvas = Image.new('RGB', size, '#15151b')
    artwork = ImageOps.contain(image, (size[0] - margin*2, size[1] - margin*2), Image.Resampling.LANCZOS)
    canvas.paste(artwork, ((size[0]-artwork.width)//2, (size[1]-artwork.height)//2))
    return canvas

def save(image, filename):
    path = ASSETS / filename
    image.save(path, optimize=True)
    data = path.read_bytes()
    if len(data) > 320_000:
        image.quantize(colors=192, method=Image.Quantize.MEDIANCUT).save(path, optimize=True)
        data = path.read_bytes()
    assert len(data) <= 320_000
    return {'file': filename, 'sha256': hashlib.sha256(data).hexdigest()}

entries, sources, seen = [], [], {}
paths = json.loads((ROOT / 'tools/staff-photo-inputs.json').read_text(encoding='utf-8'))
for reference, source in enumerate(paths, 1):
    path = Path(source)
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    if digest in seen:
        sources.append({'reference': reference, 'duplicateOf': seen[digest], 'sha256': digest})
        continue
    seen[digest] = reference
    sources.append({'reference': reference, 'source': str(path), 'sha256': digest})
    for variant, artwork in [('photo', path), ('art', DEST / f'art/{reference:03}.png')]:
        if not artwork.exists():
            continue
        with Image.open(artwork) as opened:
            image = ImageOps.exif_transpose(opened).convert('RGB')
        motif = fit(image, (160,256), 2)
        cape = Image.new('RGB',(1024,512),'#15151b')
        cape.paste(motif,(16,16))
        cape.paste(ImageOps.mirror(motif),(192,16))
        # Fill the edge strips next to both cloth faces, avoiding light seams.
        cape.paste(motif.crop((0,0,1,256)).resize((16,256)),(0,16))
        cape.paste(motif.crop((159,0,160,256)).resize((16,256)),(176,16))
        cape.paste(motif.crop((0,0,160,1)).resize((160,16)),(16,0))
        cape.paste(motif.crop((0,255,160,256)).resize((160,16)),(176,0))
        shield = Image.new('RGB',(512,512),'#15151b')
        shield_art = ImageOps.contain(image,(272,368),Image.Resampling.LANCZOS)
        shield.paste(shield_art,((512-shield_art.width)//2,32+(368-shield_art.height)//2))
        draw=ImageDraw.Draw(shield)
        draw.line([(18,48),(90,12),(422,12),(494,48),(494,340),(256,500),(18,340),(18,48)], fill='#a99b83', width=5)
        for kind, texture, preview in [('cape',cape,motif),('shield',shield,shield.resize((128,128),Image.Resampling.LANCZOS))]:
            name=f'{variant}_{reference:03}_{kind}'
            entries.append({'kind':kind,'id':f'staff/{variant}_{reference:03}',
                            'label':f'{"Photo" if variant=="photo" else "Art"} {reference:02}',
                            'texture':save(texture,name+'.png'), 'preview':save(preview,name+'_preview.png')})
(ASSETS/'catalog.json').write_text(json.dumps({'format':1,'entries':entries},indent=2)+'\n',encoding='utf-8')
(DEST/'inputs.json').write_text(json.dumps({'references':len(paths),'unique':len(seen),'inputs':sources},indent=2)+'\n',encoding='utf-8')
print(json.dumps({'references':len(paths),'unique':len(seen),'entries':len(entries),'photos':sum(e['id'].startswith('staff/photo_') for e in entries),'art':sum(e['id'].startswith('staff/art_') for e in entries),'bytes':sum(p.stat().st_size for p in ASSETS.glob('*.png'))}))
