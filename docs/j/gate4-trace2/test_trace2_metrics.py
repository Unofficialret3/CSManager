"""Hand-counted whole-round physical lifetime and survival endpoints."""
import copy
import unittest
from trace2_metrics import lifetimes, totals


class LifetimeTest(unittest.TestCase):
    def fixture(self):
        roster = {p: 'a' if p <= 5 else 'b' for p in range(1, 11)}
        context = dict(mapIndex=0, roundIndex=0, startTick=10,
                       sides=dict(terrorists=dict(value='a'), counterTerrorists=dict(value='b')))
        events = [dict(type='RoundLifecycle', data=dict(kind='STARTED', context=context, tickIndex=10)),
                  dict(type='Kill', data=dict(victim=dict(value=1), tickIndex=11)),
                  dict(type='FireKill', data=dict(victim=dict(value=6), tickIndex=13)),
                  dict(type='RoundEnded', data=dict(tickIndex=19, outcome=dict(winner='CT'))),
                  dict(type='RoundLifecycle', data=dict(kind='COMPLETED', context=context, tickIndex=20))]
        return events, roster

    def test_death_boundary_and_survival_denominators(self):
        rows = lifetimes(*self.fixture())
        self.assertEqual(rows[0]['T'], dict(survivors=4, players=5, livingTicks=42, wins=0))
        self.assertEqual(rows[0]['CT'], dict(survivors=4, players=5, livingTicks=43, wins=1))
        self.assertEqual(totals(rows)['ctSurvival'], (4, 5))
        self.assertEqual(totals(rows)['tMeanSampledLifetimeSeconds'], (4.2, 5))

    def test_start_tick_fire_death_has_zero_lifetime(self):
        events, roster = self.fixture(); events[2]['data']['tickIndex'] = 10
        self.assertEqual(lifetimes(events, roster)[0]['CT']['livingTicks'], 40)

    def test_terminal_firearm_death_retains_last_interval(self):
        events, roster = self.fixture(); events[1]['data']['tickIndex'] = 19
        self.assertEqual(lifetimes(events, roster)[0]['T']['livingTicks'], 50)

    def test_halftime_actual_sides(self):
        events, roster = self.fixture()
        context = events[0]['data']['context']
        context['sides'] = dict(terrorists=dict(value='b'), counterTerrorists=dict(value='a'))
        self.assertEqual(lifetimes(events, roster)[0]['CT']['livingTicks'], 42)

    def test_incomplete_unknown_duplicate_and_out_of_round_death(self):
        events, roster = self.fixture()
        cases = [events[:-1], events + events, events[:2]+[events[1]]+events[2:]]
        bad = copy.deepcopy(events); bad[1]['data']['victim']['value'] = 99; cases.append(bad)
        bad = copy.deepcopy(events); bad[1]['data']['tickIndex'] = 20; cases.append(bad)
        for case in cases:
            with self.assertRaises(ValueError): lifetimes(case, roster)


if __name__ == '__main__': unittest.main()
