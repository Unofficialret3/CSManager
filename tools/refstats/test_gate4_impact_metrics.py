"""Ordered damage joins must retain lethal visibility and exact armor depletion."""
import unittest

from tools.refstats.gate4_impact_metrics import impact_facts, summarize_impacts


def events(fire_first=False):
    """Two hits in one tick, with only the second lethal."""
    context = dict(mapIndex=0, roundIndex=0,
                   sides=dict(terrorists=dict(value='a'), counterTerrorists=dict(value='b')))
    rows = [dict(type='RoundLifecycle', data=dict(kind='STARTED', context=context))]
    if fire_first:
        rows.append(dict(type='FireKill', data=dict(tickIndex=2, thrower=dict(value=1), victim=dict(value=3))))
    for offset, amount in ((10, 30), (20, 70)):
        rows.extend([
            dict(type='CombatActivity', data=dict(kind='FIRED', tickIndex=3, offsetMs=offset,
                                                  player=dict(value=1), target=dict(value=2))),
            dict(type='Damage', data=dict(tickIndex=3, attacker=dict(value=1),
                                         victim=dict(value=2), amount=amount)),
        ])
    rows.append(dict(type='Kill', data=dict(tickIndex=3, killer=dict(value=1), victim=dict(value=2))))
    rows.append(dict(type='RoundLifecycle', data=dict(kind='COMPLETED', context=context)))
    return rows


def observations():
    """Exact impact data, including the depletion between hits."""
    base = dict(schemaVersion=1, mapIndex=0, roundIndex=0, tickIndex=3,
                shooter=1, target=2, targetSide='CT', helmet=True,
                supportingTeammates=[3], targetSeesShooter=False)
    return [dict(base, offsetMs=10, armorBefore=3, armorUsed=3, healthDamage=30),
            dict(base, offsetMs=20, armorBefore=0, armorUsed=0, healthDamage=70)]


class ImpactJoinTests(unittest.TestCase):
    def test_same_tick_lethal_hit_has_exact_opening_visibility_and_depletion(self):
        facts = impact_facts(observations(), events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})
        self.assertEqual(facts[0]['openingType'], 'FIREARM')
        self.assertEqual(facts[0]['openingImpact']['offsetMs'], 20)
        self.assertFalse(facts[0]['openingImpact']['targetSeesShooter'])
        self.assertEqual(len(facts[0]['impacts']), 2)

    def test_fire_first_excludes_later_gun_death_from_opening_metric(self):
        records = observations()
        for record in records:
            record['supportingTeammates'] = []
        facts = impact_facts(records, events(True), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})
        self.assertEqual(facts[0]['openingType'], 'FIRE')
        self.assertIsNone(facts[0]['openingImpact'])

    def test_missing_impact_fails_closed(self):
        with self.assertRaises(ValueError):
            impact_facts(observations()[:1], events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})

    def test_incorrect_armor_continuity_fails_closed(self):
        records = observations()
        records[1]['armorBefore'] = 1
        with self.assertRaises(ValueError):
            impact_facts(records, events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})

    def test_wrong_side_or_support_identity_fails_closed(self):
        records = observations()
        records[0]['supportingTeammates'] = [1]
        with self.assertRaises(ValueError):
            impact_facts(records, events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})

    def test_summary_has_firearm_opening_and_impact_denominators(self):
        rounds = impact_facts(observations(), events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})
        result = summarize_impacts([dict(series='one', rounds=rounds)], bootstrap_samples=0)
        metrics = result['sides']['CT']['metrics']
        self.assertEqual(metrics['openingVictimSeesShooter']['denominator'], 1)
        self.assertEqual(metrics['openingVictimSeesShooter']['value'], 0)
        self.assertEqual(metrics['openingWithVisibleSupport']['value'], 1)
        self.assertEqual(metrics['armoredHealthDamagePerImpact']['value'], 30)
        self.assertEqual(metrics['unarmoredHealthDamagePerImpact']['value'], 70)
        self.assertIsNone(result['sides']['T']['metrics']['openingVictimSeesShooter']['value'])

    def test_absent_physical_gear_stays_unavailable(self):
        records = observations()
        for record in records:
            record.update(armorBefore=None, armorUsed=None, helmet=None)
        rounds = impact_facts(records, events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: None}}, {0: 'Map1'})
        result = summarize_impacts([dict(series='one', rounds=rounds)], bootstrap_samples=0)
        metrics = result['sides']['CT']['metrics']
        self.assertEqual(metrics['knownArmorImpactFraction']['value'], 0)
        self.assertIsNone(metrics['armoredHealthDamagePerImpact']['value'])

    def test_map_cells_keep_series_that_did_not_play_the_map(self):
        rounds = impact_facts(observations(), events(), {1: 'a', 2: 'b', 3: 'b'}, {(0, 0): {2: 3}}, {0: 'Map1'})
        first = dict(rounds[0], mapId='Map1')
        second = dict(rounds[0], mapId='Map2')
        result = summarize_impacts([dict(series='one', rounds=[first], mapIds=['Map1','Map2','Map3']),
                                    dict(series='two', rounds=[second], mapIds=['Map1','Map2','Map3'])],
                                   bootstrap_samples=0)
        self.assertEqual(result['byMap']['Map1']['series'], 2)
        self.assertEqual(result['byMap']['Map1']['seriesWithPlayedMap'], 1)
        self.assertEqual(result['byMap']['Map1']['sides']['CT']['metrics']
                         ['openingVictimSeesShooter']['denominator'], 1)
        self.assertEqual(result['unplayedMapIds'], ['Map3'])

    def test_map_identity_uses_pool_index_instead_of_played_order(self):
        raw = events()
        for event in raw:
            if event['type'] == 'RoundLifecycle':
                event['data']['context']['mapIndex'] = 6
        records = observations()
        for record in records:
            record['mapIndex'] = 6
        rounds = impact_facts(records, raw, {1: 'a', 2: 'b', 3: 'b'}, {(6, 0): {2: 3}}, {6: 'Map7'})
        self.assertEqual(rounds[0]['mapId'], 'Map7')


if __name__ == '__main__':
    unittest.main()
