"""Keep observed phase roles tied to delivered calls and exact side-local slots."""
import unittest
from trace_join import roles_at


class TraceRoleTest(unittest.TestCase):
    def fixture(self):
        graphs = [dict(id='plan', side='T', startPhase='gather', phases=[
            dict(id='gather', slots=[dict(role='Support'), dict(role='Entry')]),
            dict(id='execute', slots=[dict(role='Entry'), dict(role='Support')])])]
        events = [dict(tickIndex=0, side='T', kind='SELECTED', detail='plan suggested=plan'),
                  dict(tickIndex=10, side='T', kind='CALL_ISSUED', detail='execute'),
                  dict(tickIndex=15, side='T', kind='CALL_DELIVERED', detail='execute')]
        return graphs, events

    def test_issued_call_does_not_change_active_role_before_delivery(self):
        graphs, events = self.fixture()
        self.assertEqual(roles_at(graphs, events, 'T', [7, 2], 14)[7],
                         dict(plan='plan', phase='gather', activeRole='Support', slot=0))
        self.assertEqual(roles_at(graphs, events, 'T', [7, 2], 15)[7],
                         dict(plan='plan', phase='execute', activeRole='Entry', slot=0))

    def test_unresolved_phase_and_other_side_do_not_invent_roles(self):
        graphs, events = self.fixture()
        self.assertEqual(roles_at(graphs, events, 'CT', [7, 2], 20)[7]['activeRole'], None)
        events.append(dict(tickIndex=16, side='T', kind='CALL_DELIVERED', detail='unknown'))
        self.assertIsNone(roles_at(graphs, events, 'T', [7, 2], 20)[7]['activeRole'])

    def test_duplicate_plan_identity_is_ambiguous_instead_of_arbitrary(self):
        graphs, events = self.fixture()
        self.assertIsNone(roles_at(graphs + graphs, events, 'T', [7, 2], 20)[7]['activeRole'])
