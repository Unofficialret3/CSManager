"""Reject incomplete or confounded controlled-importance comparison inventories."""
import copy
import unittest
from campaign import build_campaign, validate_campaign

class PressureCampaignTest(unittest.TestCase):
    def test_complete_six_arm_budget_and_exact_paired_map_seed_identity(self):
        plan=build_campaign(); validate_campaign(plan)
        self.assertEqual(6000,plan['totalMatches'])
        groups={}
        for arm in plan['arms']:
            groups.setdefault((arm['mode'],arm['contrast']),[]).append(arm)
        self.assertEqual(6,len(groups))
        identities=[]
        for arms in groups.values():
            units=[(a['forceMap'],seed) for a in arms for seed in range(a['firstSeed'],a['firstSeed']+a['count'])]
            self.assertEqual(1000,len(units));self.assertEqual(1000,len(set(units)));identities.append(units)
        self.assertTrue(all(v==identities[0] for v in identities))
        self.assertEqual(list(range(4204300000,4204301000)),[s for _,s in identities[0]])
        self.assertEqual([143]*6+[142],[a['count'] for a in next(iter(groups.values()))])
    def test_composure_and_consistency_are_independent(self):
        for arm in build_campaign()['arms']:
            self.assertEqual(50,arm['consistency'] if arm['contrast']=='composure90' else arm['composure'])
            self.assertEqual(1,arm['bestOf']);self.assertEqual('TEAM',arm['scope'])
    def test_reject_undeclared_inputs_or_incomplete_budget(self):
        for key,value in [('count',142),('composure',70),('firstSeed',4204300001),('forceMap','Map7'),('mode','NATURAL')]:
            plan=copy.deepcopy(build_campaign());plan['arms'][0][key]=value
            with self.assertRaises(ValueError):validate_campaign(plan)
        plan=build_campaign();plan['arms'].pop()
        with self.assertRaises(ValueError):validate_campaign(plan)
