"""Apply once after the Zombie AU attachment and texture passes."""
import copy
import json
import uuid
from surface_finish import MANIFEST, layout_digest

def attach(nodes, source, uid):
    for group in nodes:
        if isinstance(group, dict):
            children = group['children']
            if source in children:
                children.append(uid)
                return True
            if attach(children, source, uid):
                return True
    return False

def detail(source, label, x, y, z, w, h, depth, angle=0):
    part = copy.deepcopy(next(e for e in model['elements'] if e['name']==source))
    uid = str(uuid.uuid5(uuid.NAMESPACE_URL, key+'/'+label))
    assert attach(model['outliner'], part['uuid'], uid)
    part.update(name='face_detail_'+label, uuid=uid, origin=[x,y,z], rotation=[0,0,angle])
    for field, sign in [('from',-1),('to',1)]:
        part[field] = [a+sign*b/2 for a,b in zip(part['origin'],(w,h,depth))]
    model['elements'].append(part)

manifest = json.loads(MANIFEST.read_text())
for role in ('edward','oliver','lana'):
    key = 'zombie_'+role
    path = MANIFEST.parents[2]/'src/main/resources/assets/fpe/bbmodels'/(key+'.bbmodel')
    model = json.loads(path.read_text())
    if any(e['name'].startswith('face_detail_') for e in model['elements']):
        continue
    entry = manifest['models'][key]
    assert layout_digest(model)==entry['layout_sha256']
    if role=='edward':
        for e in model['elements']:
            n = e['name']
            if n.startswith('horn_'):
                e['to'][1] += .35
                for field in ('from','to','origin'):
                    e[field][2] -= 1.4
            if n.startswith(('eye_outline','white_eye','eye_pupil')):
                for field in ('from','to'):
                    e[field][2] -= .22
                if n.startswith('eye_outline'):
                    e['to'][2] += .23
        detail('eye_outline_r_0','bridge',0,31.76,-2.43,.55,.2,.2)
        for s in (-1,1):
            detail('white_eye_l_0','glint'+str(s),s*1.18+.12,31.89,-2.69,.19,.21,.09)
            detail('eye_outline_l_0','rim'+str(s),s*2.43,31.77,-2.18,.66,.22,.68)
            detail('upper_fang_0_0_0','drip'+str(s),s*1.44,28.74,-2.12,.17,.58,.21)
    elif role=='oliver':
        for part in model['elements']:
            if part['name']=='shirt_diamond':
                part['to'][2]=-1.18
        detail('mouth_line','binding',-.82,32.52,-2.275,3.10,.86,.26,16)
        detail('head_volume_0','bandage',-.82,32.52,-2.31,2.91,.69,.29,16)
        for i,offset in enumerate((-.34,.34)):
            detail('mouth_line','stitch'+str(i),-.82+offset,32.52+offset*.29,-2.47,.075,.59,.06,16)
        detail('mouth_line','edge',-.73,32.19,-2.465,2.85,.065,.055,16)
        for s in (-1,1):
            detail('head_volume_0','reflection'+str(s),s*1.155+.28,30.89,-2.36,.24,.3,.09,-25)
            detail('mouth_line','crease'+str(s),s*.83,28.54,-2.14,.08,.4,.13,-s*45)
    else:
        for e in model['elements']:
            if e['name']=='dead_eye':
                e['to'][2]=-1.86
                e['from'][0]=.41
                e['to'][0]=1.58
        detail('infected_face_0_0','slit',.95,30.12,-2.13,.21,.81,.09)
        detail('dead_eye','brow',1.02,30.74,-2.12,1.55,.23,.18,-16)
        detail('dead_eye','tear',1.29,29.25,-2.01,.19,.65,.24,7)
        detail('dead_eye','corner',-.99,28.6,-2.08,.69,.18,.41,-31)
        detail('dead_eye','corner2',1.04,28.57,-2.08,.6,.17,.41,27)
    entry['layout_sha256']=layout_digest(model)
    path.write_text(json.dumps(model,ensure_ascii=False,separators=(',',':')),encoding='utf8')
    MANIFEST.write_text(json.dumps(manifest,indent=2)+'\n')
