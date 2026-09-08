"""Hand-computed counterexamples guard definitions independently of the Java implementation."""
import copy
import unittest
from .metrics import compute
from .extract_sim import validate


def fixture():
    """One no-kill planted round, with stable ordered five-player teams."""
    return dict(rounds=[dict(round_id="0",source="sim",duration_s="10",winner_side="T",bomb_planted="true",end_reason="BOMB_EXPLODED")],
                players=[dict(round_id="0",player_id=str(i),team="A" if i<=5 else "B",name="p,%d\nquoted"%i,side="T" if i<=5 else "CT") for i in range(1,11)],
                kills=[],damages=[],shots=[])


def event(index, a, b, time="1", **extra):
    """Create a same-round event with explicit original ordinal."""
    return dict(round_id="0",event_index=str(index),attacker_id=str(a),victim_id=str(b),tick="10",t_s=time,weapon="ak_47",**extra)


class MetricsTest(unittest.TestCase):
    """No probabilistic expected values: each assertion follows a small explicit timeline."""

    def test_empty_round_undefined_openings(self):
        actual=compute(fixture())
        self.assertIsNone(actual["teams"][0]["opening_win_rate"])
        self.assertEqual(1,actual["teams"][0]["plant_rate"])
        self.assertEqual(0,actual["teams"][1]["plant_rate"])
        self.assertTrue(all(p["kast"]==1 for p in actual["players"]))

    def test_assist_order_threshold_and_trade_boundary(self):
        data=fixture()
        data["damages"]=[event(0,2,6,amount_health="20",is_utility="false"),
                         event(2,3,6,amount_health="90",is_utility="false"),
                         event(3,4,7,time="2",amount_health="19.999999999",is_utility="false")]
        data["kills"]=[event(1,1,6),event(4,1,7,time="2"),event(5,8,1,time="6")]
        actual=compute(data)
        players={p["player_id"]:p for p in actual["rounds"][0]["players"]}
        self.assertEqual(1,players["2"]["assists"])
        self.assertEqual(0,players["3"]["assists"])
        self.assertEqual(0,players["4"]["assists"])
        self.assertTrue(players["6"]["traded"])
        self.assertTrue(players["7"]["traded"])
        data["kills"][-1]["t_s"]="6.00001"
        self.assertFalse(next(p for p in compute(data)["rounds"][0]["players"] if p["player_id"]=="6")["traded"])

    def test_enemy_health_only_and_separate_utility(self):
        data=fixture()
        data["damages"]=[event(0,1,2,amount_health="50",is_utility="false"),event(1,1,6,amount_health="25",is_utility="true")]
        p=compute(data)["players"][0]
        self.assertEqual(25,p["adr"])
        self.assertEqual(0,p["adr_gun"])

    def test_rejects_ambiguous_order_unknown_players_and_missing_roster(self):
        data=fixture()
        data["kills"]=[event(1,1,6),event(1,2,7)]
        with self.assertRaises(ValueError): validate(data)
        data["kills"]=[event(1,1,99)]
        with self.assertRaises(ValueError): validate(data)
        data=fixture();data["players"].pop()
        with self.assertRaises(ValueError): validate(data)
