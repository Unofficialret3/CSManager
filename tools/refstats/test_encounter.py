"""Cross-check audit relationships against a separate ordinary event export."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from .encounter_report import distribution, rate, read, summarize

ROOT = Path(__file__).resolve().parents[2]


class EncounterTest(unittest.TestCase):
    """Audit statistics must keep missing values and the existing trade contract."""

    def test_missing_is_not_zero(self):
        self.assertEqual(distribution(['', None])['n'], 0)
        self.assertIsNone(distribution([])['mean'])
        self.assertEqual(distribution(['', '0', '2'])['mean'], 1)
        self.assertEqual(rate([{'x': ''}, {'x': 'false'}, {'x': 'true'}], 'x'),
                         {'n': 2, 'count': 1, 'rate': .5})

    def test_audit_trades_match_independent_kill_export(self):
        java = str(Path(os.environ['JAVA_HOME'])/'bin/java') if 'JAVA_HOME' in os.environ else 'java'
        command = [java, '-cp', str(ROOT/'batch/build/install/batch/lib/*'),
                   'io.github.unofficialret3.cssim.batch.Main', '--n', '32', '--seed', '930042']
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            for option, name in [('--audit-out', 'audit'), ('--events-out', 'events')]:
                subprocess.run(command+[option, str(directory/name), '--out', str(directory/(name+'.csv'))],
                               cwd=ROOT, check=True, capture_output=True, text=True)
            report, rounds, deaths, _, _ = summarize(directory/'audit')
            ordinary = read(directory/'events.csv')
            self.assertEqual([r['event_hash'] for r in rounds], [r['event_hash'] for r in ordinary])
            kills = read(directory/'events/kills.csv')
            self.assertEqual(len(kills), len(deaths))
            for window in (2, 3, 5):
                count = 0
                for death, kill in zip(deaths, kills):
                    self.assertEqual(death['victim'], kill['victim_id'])
                    revenge = next((next_kill for next_kill in kills
                                    if next_kill['round_id'] == kill['round_id']
                                    and int(next_kill['event_index']) > int(kill['event_index'])
                                    and next_kill['victim_id'] == kill['attacker_id']
                                    and (int(next_kill['attacker_id'])-1)//5 == (int(kill['victim_id'])-1)//5
                                    and 0 <= int(next_kill['tick'])-int(kill['tick']) <= window*10), None)
                    self.assertEqual(death[f'traded_{window}s'], str(revenge is not None).lower())
                    count += revenge is not None
                self.assertEqual(report['trade_windows'][str(window)]['count'], count)


if __name__ == '__main__':
    unittest.main()
