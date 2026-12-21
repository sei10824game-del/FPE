"""Conservative normal-model attachment polish; never rebuild geometry or animations.

Bloomie's reference shows continuous pale wrists from sleeve cuffs to hand/tool.
The generated wrists stopped 0.8 units below the sleeve cuffs. Extend their
upper ends into the cuffs, keeping the established lower hand attachments.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def main():
    path = ROOT / 'src/main/resources/assets/fpe/bbmodels/miss_bloomie.bbmodel'
    original = path.read_text(encoding='utf-8')
    model = json.loads(original)
    animations = json.dumps(model.get('animations'), sort_keys=True)
    outliner = json.dumps(model.get('outliner'), sort_keys=True)
    changed = []
    for element in model['elements']:
        if element['name'] in ('wrist_r', 'wrist_l'):
            if element['to'][1] < 16.8:
                element['to'][1] = 16.8
                changed.append(element['name'])
    assert json.dumps(model.get('animations'), sort_keys=True) == animations
    assert json.dumps(model.get('outliner'), sort_keys=True) == outliner
    if changed:
        path.write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    print('Bloomie wrist cuff continuity:', ', '.join(changed) or 'already applied')

if __name__ == '__main__':
    main()
