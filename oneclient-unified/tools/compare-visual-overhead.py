"""Compare measurements from identical isolated crowded scenes, with all models retained."""
import json,re
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'build/visual-overhead'
def load(path):return json.loads(path.read_text(encoding='utf-8-sig'))
def original():
    result=json.loads((OUT/'baseline-output.log').read_text().strip().splitlines()[-1]);assert result['passed']
    log=Path(result['log']).read_text(encoding='utf-8',errors='replace')
    return [json.loads(s) for s in re.findall(r'BADLION_VISUAL_PERFORMANCE (\{[^\r\n]+\})',log)]
def measured(phase):
    report=load(OUT/(phase+'-validation.json'));assert report['passed']
    return report['results'][0]['measurements']
checks=[]
for color,before,after in [('Static',original(),measured('performance')),('Distance',measured('distance-baseline'),measured('distance'))]:
    for mode in ['GlowSmooth','ChamsNormal','Combined']:
        b=next(r for r in before if r['mode']==mode);a=next(r for r in after if r['mode']==mode)
        for group in ['cpu','gpu','frame']:assert min(b[group]['samples'],a[group]['samples'])>=100
        checks.append({'colorMode':color,'mode':mode,'baseline':b,'candidate':a,
            'cpuMedianReductionPercent':round(100*(1-a['cpu']['p50Millis']/b['cpu']['p50Millis']),2),
            'gpuMedianReductionPercent':round(100*(1-a['gpu']['p50Millis']/b['gpu']['p50Millis']),2)})
improved=all(r['cpuMedianReductionPercent']>0 and r['gpuMedianReductionPercent']>0 for r in checks)
report={'clientVersion':'0.1.53','baselineVersion':'0.1.52','improved':improved,
 'scene':{'minecraft':'1.8.9','resolution':[2560,1440],'players':64,'stepTicks':300,'warmupTicks':120,'concurrentGamesOrBuilds':False},
 'checks':checks,'limits':['Owned offline fixture; results do not guarantee FPS on external servers.','OpenGL CPU/GPU timing; native version/style matrix is separate.']}
(OUT/'performance-comparison.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps({'improved':improved,'checks':[{k:r[k] for k in ['colorMode','mode','cpuMedianReductionPercent','gpuMedianReductionPercent']} for r in checks]}))
assert improved,'No consistent improvement across the measured scenes'
