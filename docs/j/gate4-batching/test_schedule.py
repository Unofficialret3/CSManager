"""Stop batching at holes, boundaries, and retained partial evidence."""
import unittest
from schedule_core import missing_ranges


class SchedulingTest(unittest.TestCase):
    def test_batches_never_cross_a_verified_seed_or_arm_boundary(self):
        self.assertEqual(missing_ranges(7, {0, 3}, 2), [(1, 2), (4, 2), (6, 1)])
        self.assertEqual(missing_ranges(2, {0, 1}, 50), [])

    def test_out_of_inventory_records_and_invalid_chunks_fail(self):
        for args in ((7, {7}, 2), (7, {-1}, 2), (7, set(), 0), (7, set(), True)):
            with self.assertRaises(ValueError):
                missing_ranges(*args)
