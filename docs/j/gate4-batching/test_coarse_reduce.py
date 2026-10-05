"""Verify paired coarse effects and stratified complete-seed resampling."""
import unittest
from coarse_reduce import estimates

class CoarseTest(unittest.TestCase):
    def test_shared_noise_cancels_in_all_contrasts(self):
        r=estimates([('a',[(n,1),(n+1,1),(n+2,1)]) for n in (0,1,3)],40)
        for key,value in [('50_TO_70',1),('70_TO_90',1),('50_TO_90',2),('CURVATURE',0)]:
            self.assertAlmostEqual(r[key]['delta'],value)
            for bound in r[key]['ci95']:self.assertAlmostEqual(bound,value)
    def test_map_strata_are_retained(self):
        rows=[('a',[(0,1),(0,1),(1,1)])]*3+[('b',[(0,1),(0,1),(0,1)])]
        r=estimates(rows,40)['50_TO_90'];self.assertEqual(r['ci95'],[.75,.75])
    def test_missing_exposure_is_unavailable(self):
        r=estimates([('a',[(0,0),(0,1),(0,1)])]*2,10)
        self.assertIsNone(r['50_TO_90']['delta']);self.assertIsNone(r['CURVATURE']['ci95'])
    def test_incomplete_vector_fails(self):
        with self.assertRaises(ValueError):estimates([('a',[(1,1)])],10)
