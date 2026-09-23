"""Protect IGL inference from missing-timing and pairing mistakes."""
import unittest
from .pre_j_igl_report import paired, metric


class IglReportTest(unittest.TestCase):
    def test_conditional_timing_does_not_average_absence_sentinels(self):
        left = [dict(seed='1', plant_s='10'),dict(seed='2', plant_s='-1'),dict(seed='3', plant_s='30')]
        right = [dict(seed='1', plant_s='15'),dict(seed='2', plant_s='20'),dict(seed='3', plant_s='-1')]
        result = paired(left,right,'plant_s')
        self.assertEqual(1,result['n'])
        self.assertEqual(5,result['mean'])
        self.assertEqual(0,metric(left[1],'plant_s_observed'))

    def test_pairing_rejects_different_seed_order(self):
        with self.assertRaisesRegex(ValueError,'Unpaired'):
            paired([dict(seed='1',ct_win='1')],[dict(seed='2',ct_win='1')],'ct_win')

    def test_timeout_is_not_a_successful_release(self):
        self.assertEqual(0,metric(dict(request_effects='0',calls='1',fallbacks='1'),'release'))
        self.assertEqual(0,metric(dict(request_effects='1',calls='0',fallbacks='0'),'release'))
        self.assertEqual(1,metric(dict(request_effects='1',calls='1',fallbacks='0'),'release'))

    def test_same_zone_repeats_are_team_and_kind_scoped(self):
        row=dict(throw_detail='1:1:FLASH:A;2:6:FLASH:A;3:2:SMOKE:A;4:3:FLASH:A;60:4:FLASH:A')
        self.assertEqual(1,metric(row,'same_zone_repeat_throws'))
        self.assertEqual(.1,metric(row,'first_throw_s'))
        self.assertEqual(-1,metric(dict(throw_detail=''),'first_throw_s'))
