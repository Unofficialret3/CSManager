"""Scheduling checks independent of simulation behavior."""
import unittest
from parallel_campaign import ordered_arms, validate_workers


class ParallelSchedulingTest(unittest.TestCase):
    def test_complete_arm_inventory_and_composure_first(self):
        arms = [dict(name='b', axis='AIMING', forceMap='Map1', value=50),
                dict(name='c', axis='COMPOSURE', forceMap='-', value=50),
                dict(name='a', axis='COMPOSURE', forceMap='Map1', value=50)]
        ordered = ordered_arms(arms)
        self.assertEqual([a['name'] for a in ordered], ['a', 'c', 'b'])
        self.assertEqual(sorted(a['name'] for a in ordered), ['a', 'b', 'c'])

    def test_worker_bounds(self):
        for value in (0, 9, True, 1.5):
            with self.assertRaises(ValueError): validate_workers(value)
        for value in (1, 4, 8): self.assertEqual(validate_workers(value), value)


if __name__ == '__main__': unittest.main()
