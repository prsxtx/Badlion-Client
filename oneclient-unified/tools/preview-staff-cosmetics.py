import html
import json
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageOps

ROOT=Path(__file__).resolve().parents[1]/'build/staff-cosmetics'
entries=json.loads((ROOT/'assets/catalog.json').read_text())['entries']
font=ImageFont.truetype('C:/Windows/Fonts/segoeui.ttf',17)
mask=Image.new('L',(512,512));ImageDraw.Draw(mask).polygon([(10,40),(82,0),(430,0),(502,40),(502,353),(384,453),(256,512),(128,453),(10,353)],fill=255)
previews=ROOT/'previews';previews.mkdir(exist_ok=True)
for entry in entries:
    if entry['kind']=='shield':
        image=Image.open(ROOT/'assets'/entry['texture']['file']).convert('RGBA');image.putalpha(mask)
        image.save(previews/entry['texture']['file'])
art=sorted((ROOT/'art').glob('*.png'))
assert len(art)==52
for start in range(0,len(art),16):
    subset=art[start:start+16];board=Image.new('RGB',(800,((len(subset)+3)//4)*296),'#10121a');draw=ImageDraw.Draw(board)
    for index,path in enumerate(subset):
        x=(index%4)*200;y=(index//4)*296
        thumb=ImageOps.contain(Image.open(path),(176,256),Image.Resampling.LANCZOS)
        board.paste(thumb,(x+(200-thumb.width)//2,y));draw.text((x+10,y+261),'Art '+path.stem,fill='#e5e8ef',font=font)
    board.save(ROOT/f'art-overview-{start//16+1}.jpg',quality=93)
sample=Image.new('RGB',(920,1230),'#10121a');draw=ImageDraw.Draw(sample)
for column,label in enumerate(['Photo Cape','Photo Shield','Art Cape','Art Shield']):draw.text((column*230+18,12),label,fill='#e5e8ef',font=font)
for row,number in enumerate([12,18,26,50]):
    for column,(variant,kind)in enumerate([('photo','cape'),('photo','shield'),('art','cape'),('art','shield')]):
        x=column*230;y=48+row*294
        path=(ROOT/'assets'/f'{variant}_{number:03}_cape_preview.png')if kind=='cape'else(previews/f'{variant}_{number:03}_shield.png')
        image=ImageOps.contain(Image.open(path),(208,256),Image.Resampling.LANCZOS).convert('RGBA')
        sample.paste(image,(x+(230-image.width)//2,y),image)
        draw.text((x+16,y+258),f'{variant.title()} {number:02}',fill='#b9c4d8',font=font)
sample.save(ROOT/'cape-shield-preview.png')
cards=[]
for entry in entries:
    source='assets/'+entry['preview']['file'] if entry['kind']=='cape'else'previews/'+entry['texture']['file']
    cards.append(f'<article data-kind="{entry["kind"]}" data-style="{entry["id"].split("/")[1].split("_")[0]}"><img loading="lazy" src="{source}" alt="{html.escape(entry["label"])} {entry["kind"]}"><p>{html.escape(entry["label"])} · {entry["kind"].title()}</p></article>')
page='''<!doctype html><html lang="de"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Private Cape- und Schildsammlung</title><style>body{font:16px system-ui;background:#10121a;color:#e5e8ef;margin:32px}header{max-width:920px;margin:auto}h1{font-size:30px;margin-bottom:8px}p{color:#a8b7ce}nav{display:flex;gap:8px;margin:24px 0}button{font:inherit;color:inherit;border:1px solid #33415a;background:#1b2434;padding:9px 16px;border-radius:8px;cursor:pointer}button[aria-pressed=true]{background:#456994}main{display:grid;grid-template-columns:repeat(auto-fill,minmax(180px,1fr));gap:16px;max-width:1300px;margin:auto}article{background:#181e2a;border:1px solid #29354a;border-radius:12px;padding:12px;text-align:center}img{width:100%;height:256px;object-fit:contain}article p{font-size:14px}article[hidden]{display:none}</style><header><h1>52 Motive. Foto &amp; Art.</h1><p>Jeweils als Cape und Schild · Private Sammlung für Admin und SrMod</p><nav><button aria-pressed="true" data-filter="all">Alle</button><button data-filter="photo">Foto</button><button data-filter="art">Art</button><button data-filter="cape">Capes</button><button data-filter="shield">Schilde</button></nav></header><main>'''+''.join(cards)+'''</main><script>document.querySelectorAll('button').forEach(b=>b.onclick=()=>{document.querySelectorAll('button').forEach(v=>v.setAttribute('aria-pressed',v===b));document.querySelectorAll('article').forEach(a=>a.hidden=b.dataset.filter!=='all'&&a.dataset.kind!==b.dataset.filter&&a.dataset.style!==b.dataset.filter)})</script></html>'''
(ROOT/'index.html').write_text(page,encoding='utf-8')
print('Created four art overview pages, shield silhouettes, comparison preview and local gallery.')
