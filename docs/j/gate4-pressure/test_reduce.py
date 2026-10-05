"""Check that matched pressure uncertainty keeps all six arms together."""
import unittest
import tempfile
from pathlib import Path
from reduce_core import matched_estimates, summarize


class MatchedPressureTest(unittest.TestCase):
    def test_partial_capture_cannot_enter_population_estimates(self):
        from report import require_inventory
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            arms = [dict(mode='LOW', name='fixture', count=2)]
            target = root / 'LOW' / 'fixture'
            target.mkdir(parents=True)
            (target / 'verified-0001.json').write_text('{}')
            with self.assertRaises(ValueError):
                require_inventory(root, arms)
            (target / 'verified-0002.json').write_text('{}')
            require_inventory(root, arms)

    def test_opposite_pressure_effects_and_consistency_are_retained(self):
        # Columns: LOW baseline/composure/consistency, then HIGH counterparts.
        rows = [[(0, 1), (1, 1), (0, 1), (1, 1), (0, 1), (1, 1)]] * 3
        result = matched_estimates(rows, 40, 20261003)
        self.assertEqual(result['LOW_COMPOSURE']['delta'], 1)
        self.assertEqual(result['HIGH_COMPOSURE']['delta'], -1)
        self.assertEqual(result['COMPOSURE_INTERACTION']['delta'], -2)
        self.assertEqual(result['COMPOSURE_INTERACTION']['ci95'], [-2, -2])
        self.assertEqual(result['CONSISTENCY_INTERACTION']['delta'], 0)

    def test_missing_exposure_is_unavailable_instead_of_zero(self):
        rows = [[(0, 0)] * 6] * 2
        result = matched_estimates(rows, 40, 20261003)
        self.assertIsNone(result['LOW_COMPOSURE']['delta'])
        self.assertIsNone(result['COMPOSURE_INTERACTION']['ci95'])

    def test_shared_seed_resampling_keeps_identical_effects_cancelled(self):
        rows = [[(0, 1), (1, 1), (0, 1), (0, 1), (1, 1), (0, 1)],
                [(1, 1), (0, 1), (1, 1), (1, 1), (0, 1), (1, 1)]]
        result = matched_estimates(rows, 100, 20261003)
        self.assertEqual(result['COMPOSURE_INTERACTION']['ci95'], [0, 0])

    def test_rejects_incomplete_or_invalid_six_arm_vectors(self):
        for rows in ([], [[(0, 1)] * 5], [[(-1, 1)] * 6], [[(1, -1)] * 6]):
            with self.assertRaises(ValueError):
                matched_estimates(rows, 40, 20261003)

    def test_team_survival_uses_actual_side_and_persistent_identity(self):
        facts = [dict(mapIndex=0, roundIndex=0, durationSeconds=10,
                      openingObserved=1, openingSecondsTotal=2, plantEligible=1,
                      defused=0, tArmoredRiflePlayers=5, ctArmoredRiflePlayers=0,
                      smokeThrows=0, flashThrows=1)]
        rounds = [dict(context=dict(mapIndex=0, roundIndex=0,
                       sides=dict(terrorists=dict(value='home'), counterTerrorists=dict(value='away'))),
                       outcome=dict(winner='T'), players=[
                           dict(team=dict(value='home'), survived=True, tradedDeath=False),
                           dict(team=dict(value='away'), survived=False, tradedDeath=True)])]
        result = summarize(facts, rounds, 'home', 'home')
        self.assertEqual(result['ALL']['teamWin'], (1, 1))
        self.assertEqual(result['T']['teamSurvival'], (1, 1))
        self.assertEqual(result['CT']['teamSurvival'], (0, 0))
        self.assertEqual(result['ALL_TEN_ARMORED']['roundWin'], (0, 0))
        self.assertEqual(result['A_ARMORED']['roundWin'], (1, 1))
        with self.assertRaises(ValueError):
            summarize(facts, [], 'home', 'home')
