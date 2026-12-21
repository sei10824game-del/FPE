"""Refine phase-three membrane contour without regenerating animated models."""
import copy
import json
import math
from pathlib import Path
import uuid

ROOT = Path(__file__).resolve().parents[2]
OUTLINE = [(4,21.1),(9.2,28),(10.6,34.2),(15.4,35.5),(29.1,45),(27.63,39.5),(26.6,33.1),(27.6,30.2),(29.1,28),(23.4,26.2),(18.9,23.2),(15.2,17),(13.5,20.7),(11.7,22.3),(9,20.4),(5.7,18.8)]

def polish():
    path = ROOT / 'src/main/resources/assets/fpe/bbmodels/paperblight_phase3.bbmodel'
    data = json.loads(path.read_text(encoding='utf-8'))
    if any(e['name'].startswith('smooth_membrane_') for e in data['elements']):
        return
    old = [e for e in data['elements'] if e['name'].startswith('membrane_')]
    if not old:
        raise ValueError('No phase-three membrane geometry found')
    scale = min(e['from'][1] for e in old) / 17
    replacements = {}
    added = []
    for e in old:
        _, side, row, pair = e['name'].split('_')
        row, pair = int(row), int(pair)
        ids = []
        for part in range(4):
            y = 17 + row * .46 + part * .115
            mid = y + .0575
            xs = sorted(a+(c-a)*(mid-b)/(d-b) for (a,b),(c,d) in zip(OUTLINE,OUTLINE[1:]+OUTLINE[:1]) if min(b,d)<=mid<max(b,d))
            if pair*2+1 >= len(xs):
                continue
            sign = 1 if side=='r' else -1
            lo,hi = sorted(sign*x*scale for x in xs[pair*2:pair*2+2])
            item = copy.deepcopy(e)
            item['name'] = f'smooth_membrane_{side}_{row}_{pair}_{part}'
            item['uuid'] = str(uuid.uuid5(uuid.NAMESPACE_URL,e['uuid']+':membrane:'+str(part)))
            item['from'] = [round(lo,4),round(y*scale,4),e['from'][2]]
            item['to'] = [round(hi,4),round((y+.116)*scale,4),e['to'][2]]
            added.append(item)
            ids.append(item['uuid'])
        replacements[e['uuid']] = ids
    def update(nodes):
        result=[]
        for node in nodes:
            if isinstance(node,dict):
                node['children']=update(node.get('children',[]))
                result.append(node)
            else:
                result.extend(replacements.get(node,[node]))
        return result
    data['outliner']=update(data['outliner'])
    data['elements']=[e for e in data['elements'] if e['uuid'] not in replacements]+added
    path.write_text(json.dumps(data,ensure_ascii=False,separators=(',',':')),encoding='utf-8')

if __name__=='__main__':
    polish()
