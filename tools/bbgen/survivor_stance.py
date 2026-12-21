"""Separate seven survivors' idle boots without altering their attack/rest poses."""
import json
from pathlib import Path

TARGETS = tuple('survivor_' + name for name in ('alice', 'grace', 'demi', 'riley', 'lizzy', 'kevin', 'oliver'))


def neutral_idle_pose(name, pose):
    """Keep knee flex, upper-body motion and foot rotations; remove inward hip roll."""
    if name in TARGETS:
        pose = dict(pose)
        for bone in ('leg_r', 'leg_l'):
            x, y, _ = pose[bone]
            pose[bone] = (x, y, 0)
    return pose


def main():
    models = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/fpe/bbmodels'
    for name in TARGETS:
        path = models / (name + '.bbmodel')
        model = json.loads(path.read_text(encoding='utf-8'))
        idle = next(a for a in model['animations'] if a['name'] == 'idle')
        changed = 0
        for animator in idle['animators'].values():
            if animator.get('name') not in ('leg_r', 'leg_l'):
                continue
            for key in animator['keyframes']:
                if key['channel'] == 'rotation':
                    for point in key['data_points']:
                        if float(point.get('z', 0)) != 0:
                            point['z'] = 0
                            changed += 1
        if changed:
            path.write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
        print(name, 'idle roll keys corrected:', changed)


if __name__ == '__main__':
    main()
