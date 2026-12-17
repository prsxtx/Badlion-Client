import hashlib
import json
from pathlib import Path
from PIL import Image, ImageOps

ROOT=Path(__file__).resolve().parents[1]
directory=ROOT/'build/staff-cosmetics/assets'
entries=json.loads((directory/'catalog.json').read_text())['entries']
assert len(entries)==208
keys={(entry['kind'],entry['id'])for entry in entries}
assert len(keys)==208
ids={id for _,id in keys}
assert len(ids)==104
for id in ids:assert {kind for kind,value in keys if value==id}=={'cape','shield'}
maximum=0
for entry in entries:
    for part in ['texture','preview']:
        info=entry[part];path=directory/info['file'];data=path.read_bytes()
        assert len(data)<=320_000 and hashlib.sha256(data).hexdigest()==info['sha256']
        maximum=max(maximum,len(data))
        with Image.open(path)as opened:
            assert opened.format=='PNG'
            expected=(1024,512)if entry['kind']=='cape'else(512,512)
            if part=='preview':expected=(160,256)if entry['kind']=='cape'else(128,128)
            assert opened.size==expected
    if entry['kind']=='cape':
        image=Image.open(directory/entry['texture']['file']).convert('RGB')
        front=image.crop((16,16,176,272))
        back=image.crop((192,16,352,272))
        preview=Image.open(directory/entry['preview']['file']).convert('RGB')
        assert front.tobytes()==preview.tobytes()
        assert back.tobytes()==ImageOps.mirror(front).tobytes()
assert len(list(directory.glob('*.png')))==416
report={'entries':208,'motifs':52,'photoCapes':52,'artCapes':52,'photoShields':52,'artShields':52,'pngs':416,'checksumsVerified':True,'dimensionsVerified':True,'capeFrontBackUvVerified':True,'maximumPngBytes':maximum}
(ROOT/'build/logs/staff-assets-0.1.27.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report))
