"""Close Petunia's palm-to-claw gaps without changing claws or their animation pivots.

Claw roots point down from y=13.975; their rotated tops reach only
14.07–14.09, below the original palm bottom14.2975. Extend palms0.25.
Edward needs a neck bridge: its entire torso is separated from the head.
"""
import copy
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def main():
    path = ROOT / 'src/main/resources/assets/fpe/bbmodels/zombie_petunia.bbmodel'
    model = json.loads(path.read_text(encoding='utf-8'))
    before = copy.deepcopy(model)
    changed = []
    for e in model['elements']:
        if e['name'] in ('hand_r', 'hand_l'):
            assert e['from'][1] in (14.2975, 14.0475)
            if e['from'][1] != 14.0475:
                e['from'][1] = 14.0475
                changed.append(e['name'])
    check = copy.deepcopy(model)
    for e, old in zip(check['elements'], before['elements']):
        if e['name'] in ('hand_r', 'hand_l'):
            e['from'][1] = old['from'][1]
    assert check == before, 'Only palm lower bounds may change'
    if changed:
        path.write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    print('Extended palms:', ', '.join(changed) or 'already applied')
    path = ROOT / 'src/main/resources/assets/fpe/bbmodels/zombie_edward.bbmodel'
    model = json.loads(path.read_text(encoding='utf-8'))
    if any(e['name'] == 'neck_bridge' for e in model['elements']):
        print('Edward neck: already applied')
        return
    before = copy.deepcopy(model)
    bridge = copy.deepcopy(next(e for e in model['elements'] if e['name'] == 'collar_-1_0_0'))
    bridge.update(name='neck_bridge', uuid='4caa3bab-5c65-53bf-ab90-f188f2b4e812',
                  **{'from': [-0.85, 26.6, -0.75], 'to': [0.85, 28.65, 0.75],
                     'origin': [0, 27.625, 0]})
    model['elements'].append(bridge)
    def attach(nodes):
        for node in nodes:
            if isinstance(node, dict):
                if node['name'] == 'chest':
                    node['children'].append(bridge['uuid'])
                    return True
                if attach(node['children']):
                    return True
        return False
    assert attach(model['outliner'])
    assert model['elements'][:-1] == before['elements']
    assert model.get('animations') == before.get('animations')
    assert model['textures'] == before['textures']
    path.write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    print('Added Edward neck bridge')


if __name__ == '__main__':
    main()
