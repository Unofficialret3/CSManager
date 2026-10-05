"""Owner-approved 50/70/90 exploratory study; the original campaign stays historical."""
import json
from pathlib import Path


def build_campaign():
    """Retain all eleven axes and eight map/format cells with fresh matched seeds."""
    original = json.loads((Path(__file__).parents[1] / 'gate4-sweeps/campaign.json').read_text())
    axes = sorted({(a['axis'], a['skill'], a['scope']) for a in original['arms']})
    arms = []
    for axis_index, (axis, skill, scope) in enumerate(axes):
        for map_index in range(8):
            bo3 = map_index == 7
            map_name = '-' if bo3 else f'Map{map_index+1}'
            first_seed = 4230000000 + axis_index * 100000 + (10000 if bo3 else map_index * 1000)
            for value in (50, 70, 90):
                arms.append(dict(name=f'{axis}-{"BO3" if bo3 else map_name}-{value}', axis=axis,
                    skill=skill, scope=scope, value=value, forceMap=map_name, bestOf=3 if bo3 else 1,
                    count=100 if bo3 else 200, firstSeed=first_seed))
    return dict(schemaVersion=1, study='Owner-approved coarse three-value attribute study',
        pool=original['pool'], totalSeries=49500, arms=arms, bootstrapSamples=2000,
        bootstrapSeed=20261005, exploratory=True, acceptedPolicyChanged=False,
        values=[50, 70, 90], supersedesBudgetOnly='366300 units at nine values',
        fineStepCurveAcceptance=False, partialOriginalCampaignExcludedFromEstimation=True)


def validate_campaign(plan):
    """Fail closed on missing axes, altered counts, seeds, pairing, or scope."""
    if plan != build_campaign():
        raise ValueError('Coarse study differs from owner-approved inventory')
    return plan['arms']


if __name__ == '__main__':
    target = Path(__file__).with_name('attribute-campaign.json')
    with target.open('x') as stream:
        json.dump(build_campaign(), stream, sort_keys=True, indent=2)
        stream.write('\n')
