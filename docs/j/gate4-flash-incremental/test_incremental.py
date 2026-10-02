"""Hand-counted marginal flash-window fixtures."""
import unittest
import copy
from incremental import additions, reconcile, validate_primary_report


class FlashWindowTest(unittest.TestCase):
    def test_identical_overlapping_flash_adds_no_interval(self):
        first = additions((0, 0), 10, 5, 10, 100)
        self.assertEqual(first, ((15, 25), 5, 15))
        self.assertEqual(additions(first[0], 10, 5, 10, 100), ((15, 25), 0, 0))

    def test_stronger_full_window_without_later_fade_endpoint(self):
        self.assertEqual(additions((12, 30), 10, 8, 2, 100), ((18, 30), 6, 0))

    def test_expired_effect_does_not_allocate_gap(self):
        self.assertEqual(additions((5, 8), 20, 0, 3, 100), ((20, 23), 0, 3))

    def test_lifetime_and_round_end_cap_nominal_future_window(self):
        self.assertEqual(additions((0, 0), 10, 5, 10, 11), ((15, 25), 1, 1))
        self.assertEqual(additions((0, 0), 10, 5, 10, 10), ((15, 25), 0, 0))

    def test_reject_invalid_duration_and_window(self):
        for values in (((0, 0), -1, 1, 1, 10), ((5, 4), 1, 1, 1, 10),
                       ((0, 0), 1, True, 1, 10)):
            with self.assertRaises(ValueError): additions(*values)

    def fixture(self, friendly_first=False):
        context = dict(mapIndex=0, roundIndex=0, startTick=0,
                       sides=dict(terrorists=dict(value='a'), counterTerrorists=dict(value='b')))
        events = [dict(type='RoundLifecycle', data=dict(kind='STARTED', context=context, tickIndex=0))]
        throwers = [5 if friendly_first else 0, 0, 0]
        for thrower in throwers:
            events.append(dict(type='UtilityThrown', data=dict(kind='FLASH', thrower=dict(value=thrower), tickIndex=10)))
        observations = []
        for identity, thrower in enumerate(throwers[:2]):
            events.append(dict(type='PlayerBlinded', data=dict(thrower=dict(value=thrower), victim=dict(value=5),
                                                             tickIndex=11, fullBlindTicks=3, fadeTicks=5)))
            observations.append(dict(schemaVersion=1, mapIndex=0, roundIndex=0, tickIndex=11,
                                     throwId=identity, thrower=thrower, victim=5,
                                     throwerSide='CT' if thrower == 5 else 'T', victimSide='CT',
                                     fullBlindTicks=3, fadeTicks=5))
        events.append(dict(type='RoundLifecycle', data=dict(kind='COMPLETED', context=context, tickIndex=20)))
        return events, observations, {0: 'a', 5: 'b'}

    def test_distinct_throw_allocations_and_no_effect_denominator(self):
        facts = reconcile(*self.fixture())[0]['T']
        self.assertEqual(facts['flashThrows'], 3)
        self.assertEqual(facts['distinctEnemyExtendingThrows'], 1)
        self.assertEqual(facts['enemyFullBlindLivingTicksAdded'], 3)
        self.assertEqual(facts['enemyAffectedEndpointLivingTicksAdded'], 8)

    def test_friendly_prior_flash_prevents_recounting_enemy_window(self):
        facts = reconcile(*self.fixture(friendly_first=True))[0]
        self.assertEqual(facts['T']['flashThrows'], 2)
        self.assertEqual(facts['T']['distinctEnemyExtendingThrows'], 0)
        self.assertEqual(facts['CT']['distinctFriendlyExtendingThrows'], 1)

    def test_realized_window_capped_at_firearm_death_interval(self):
        events, observations, roster = self.fixture()
        events.insert(-1, dict(type='Kill', data=dict(victim=dict(value=5), tickIndex=11)))
        facts = reconcile(events, observations, roster)[0]['T']
        self.assertEqual(facts['enemyFullBlindLivingTicksAdded'], 1)
        self.assertEqual(facts['enemyAffectedEndpointLivingTicksAdded'], 1)

    def test_primary_report_requires_complete_matching_provenance(self):
        report = dict(schemaVersion=1, controlManifestSha256='m', runtimeManifestSha256='r',
                      controlReportSha256='c', reportSourceSha256='s',
                      arms=dict(map1=dict(signatureSha256='l', metrics=dict(series=500))))
        args = ('m', 'r', 'c', 's', {'map1': (500, 'l')})
        validate_primary_report(report, *args)
        for field, value in (('schemaVersion', True), ('controlManifestSha256', 'bad'),
                             ('runtimeManifestSha256', 'bad'), ('controlReportSha256', 'bad'),
                             ('reportSourceSha256', 'bad'), ('arms', {})):
            bad = copy.deepcopy(report); bad[field] = value
            with self.assertRaises(ValueError): validate_primary_report(bad, *args)
        for field, value in (('signatureSha256', 'bad'), ('metrics', {'series': 499})):
            bad = copy.deepcopy(report); bad['arms']['map1'][field] = value
            with self.assertRaises(ValueError): validate_primary_report(bad, *args)


if __name__ == '__main__': unittest.main()
