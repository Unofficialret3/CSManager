"""Declare complete matched public-importance inputs before diagnostic outcomes."""
import json
from pathlib import Path


def build_campaign():
    """Pair six independent attribute/importance arms over all 1,000 reserved seeds."""
    arms=[]
    for mode,importance in [('LOW',0),('HIGH',43/60)]:
        for contrast,skill,value,composure,consistency in [
                ('baseline','COMPOSURE',50,50,50),
                ('composure90','COMPOSURE',90,90,50),
                ('consistency90','CONSISTENCY',90,50,90)]:
            offset=0
            for index in range(7):
                count=143 if index<6 else 142
                arms.append(dict(name=f'{mode}-{contrast}-Map{index+1}', mode=mode,
                                 fixedImportance=importance,contrast=contrast,skill=skill,
                                 value=value,composure=composure,consistency=consistency,
                                 scope='TEAM',forceMap=f'Map{index+1}',bestOf=1,count=count,
                                 firstSeed=4204300000+offset))
                offset+=count
    return dict(schemaVersion=1,pool='data/match-pools/active-v1.json',totalMatches=6000,
                independentUnit='Complete matched six-arm BO1 seed vector',
                bootstrapSamples=2000,bootstrapSeed=20261003,exploratory=True,
                acceptedPolicyChanged=False,controlsTotalPressure=False,arms=arms)


def validate_campaign(plan):
    """Fail closed on any deviation from the preregistered complete comparison card."""
    if plan!=build_campaign():
        raise ValueError('Controlled-importance campaign differs from declared budget/input inventory')
    return plan['arms']


if __name__=='__main__':
    with Path(__file__).with_name('campaign.json').open('x') as stream:
        stream.write(json.dumps(build_campaign(),sort_keys=True,indent=2)+'\n')
