"""Build the immutable, complete post-J attribute sweep campaign."""
import json
from pathlib import Path

SKILLS = ('AIM', 'RIFLING', 'AWPING', 'REACTION', 'GAME_SENSE', 'CONSISTENCY',
          'COMMUNICATION', 'DISCIPLINE', 'LEADERSHIP', 'COMPOSURE')


def build_campaign():
    """Retain every declared value/context and pair seeds only within each curve."""
    axes = list(SKILLS) + ['Leadership-IGL']
    arms = []
    for index, axis in enumerate(axes):
        skill = SKILLS[index] if index < 10 else 'LEADERSHIP'
        scope = 'TEAM' if index < 10 else 'IGL'
        start = 4210000000 + index * 100000
        for map_index in range(8):
            map_ = f'Map{map_index + 1}' if map_index < 7 else '-'
            for value in range(50, 91, 5):
                arms.append(dict(name=f'{axis}-{map_ if map_ != "-" else "BO3"}-{value}',
                                 axis=axis, skill=skill, scope=scope, value=value,
                                 forceMap=map_, bestOf=1 if map_index < 7 else 3,
                                 count=500 if map_index < 7 else 200,
                                 firstSeed=start + (map_index * 1000 if map_index < 7 else 10000)))
    return dict(schemaVersion=1, pool='data/match-pools/active-v1.json', axes=axes,
                totalSeries=sum(a['count'] for a in arms), arms=arms,
                inferenceUnit='Complete match or BO3 series; paired seeds within curve',
                bootstrapSamples=2000, exploratory=True, acceptedPolicyChanged=False)


if __name__ == '__main__':
    target = Path(__file__).with_name('campaign.json')
    with target.open('x') as stream:
        stream.write(json.dumps(build_campaign(), sort_keys=True, indent=2) + '\n')
