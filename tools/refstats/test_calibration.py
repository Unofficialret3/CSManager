"""Regression checks for calibration denominators, input integrity and paired uncertainty."""
import csv
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from .calibration_reference import full_buy_rounds, measurements, cluster_intervals
from .calibration_sweeps import paired_endpoint
from .calibration_confirmation import paired_loss, verified_rounds
from .test_metrics import fixture
from .calibration_report import verdict


class CalibrationTest(unittest.TestCase):
    def test_confirmation_checks_actual_seeds_not_only_sidecar(self):
        data = fixture()
        data['source'] = dict(firstSeed=42, rounds=1)
        data['rounds'][0]['seed'] = '42'
        self.assertEqual(1, len(verified_rounds(data, 42, 1)))
        data['rounds'][0]['seed'] = '43'
        with self.assertRaisesRegex(ValueError, 'Per-round seeds'):
            verified_rounds(data, 42, 1)

    def test_seed_pairing_uses_side_and_preserves_negative_changes(self):
        rows = [dict(value=v,seed=s,a_side='CT',winner=w,event_hash=h)
                for v,s,w,h in [(50,'1','CT','a'),(50,'2','T','b'),(90,'1','T','c'),(90,'2','T','b')]]
        result = paired_endpoint(rows)
        self.assertEqual(-.5,result['change'])
        self.assertEqual(1,result['changed_event_streams'])
        self.assertLess(result['ci95'][0],-.5)
        with self.assertRaises(ValueError):
            paired_endpoint(rows[:-1])

    def test_exact_freeze_loadouts_and_corrupt_archive_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            path = root/'player_ticks.csv'
            fields = ['tick','steamid','armor_value','inventory']
            with path.open('w') as stream:
                writer=csv.DictWriter(stream,fieldnames=fields);writer.writeheader()
                for tick in [100,200,300]:
                    for pid in range(10):
                        writer.writerow(dict(tick=tick,steamid=str(pid),armor_value=100,
                                             inventory=json.dumps(['AK-47'] if tick != 300 or pid else ['Glock-18'])))
            source=dict(demoSha256='fixture')
            meta=dict(demoSha256='fixture',tables={'player_ticks.csv':{'sha256':hashlib.sha256(path.read_bytes()).hexdigest()}})
            (root/'archive.json').write_text(json.dumps(meta))
            rounds=[dict(round_id=f'demo:{tick}',round_number=str(n)) for tick,n in [(100,1),(200,2),(300,3)]]
            data=dict(source=source,rounds=rounds,players=[dict(round_id=r['round_id'],player_id=str(p)) for r in rounds for p in range(10)])
            accepted,reasons=full_buy_rounds(data,root)
            self.assertEqual(['demo:200'],accepted)
            self.assertEqual({'pistol_or_overtime':1,'not_all_ten_armor_and_primary':1},reasons)
            path.write_text(path.read_text()+'\n')
            with self.assertRaisesRegex(ValueError,'checksum'):
                full_buy_rounds(data,root)

    def test_undefined_trade_denominator_remains_unknown(self):
        player=dict(deaths=0,kast=True,survived=True,traded=False,kills=0,gun_damage=0)
        round_=dict(players=[player]*10,opening_time=None,duration_s=115,planted=False,winner_side='CT')
        result=measurements([round_])
        self.assertIsNone(result['traded_death_rate'])
        self.assertIsNone(result['opening_mean_seconds'])
        self.assertEqual(1,result['survival'])
        self.assertEqual(cluster_intervals([[round_]],10),cluster_intervals([[round_]],10))

    def test_identical_seed_pairs_have_zero_loss_difference(self):
        living=dict(deaths=0,kast=True,survived=True,traded=False,kills=1,gun_damage=50)
        dead=dict(deaths=1,kast=False,survived=False,traded=False,kills=0,gun_damage=0)
        rounds=[dict(players=[living]*5+[dead]*5,opening_time=10,duration_s=60,planted=False,winner_side='CT'),
                dict(players=[living]*4+[dead]*6,opening_time=12,duration_s=65,planted=True,winner_side='T')]
        observed=measurements(rounds)
        reference=dict(metrics=observed,ci95={k:[v-.01,v+.01] for k,v in observed.items()})
        result=paired_loss(rounds,rounds,reference)
        self.assertEqual(0,result['change'])
        self.assertEqual([0,0],result['ci95'])
        self.assertEqual('N/A (gated: J)',verdict('ct_win_rate',observed['ct_win_rate'],reference))
        self.assertEqual('MATCH',verdict('kast',observed['kast'],reference))
        self.assertEqual('OUT',verdict('kast',observed['kast']+.1,reference))
