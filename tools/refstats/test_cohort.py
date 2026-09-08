"""Synthetic multipart maps exercise reset ticks, side changes, OT and duplicate rejection."""
import hashlib
import unittest
from .cohort import merge_match, subset
from .extract_demos import normalize
from .test_demo_adapter import parser_fixture


def part(number, swapped=False):
    """One complete synthetic round with an independent demo tick origin."""
    tables,snapshots,source=parser_fixture()
    source.update(demoSha256=hashlib.sha256(str(number).encode()).hexdigest(),event="fixture",gameBuild="fixture",
                  matchUrl="https://example.invalid",playedAt="2026-09-08",parser={"version":"fixture"})
    tables["round_freeze_end"][0]["total_rounds_played"]=number-1
    if swapped:
        for p in snapshots:
            p["team_num"]=5-p["team_num"]
        tables["round_end"][0]["winner"]=3
        for kind in ("player_hurt","player_death"):
            for e in tables[kind]:
                e["attacker_team_num"],e["user_team_num"]=3,2
    return normalize(tables,snapshots,source)


class CohortTest(unittest.TestCase):
    """Never interpret file-local T/CT identities as persistent match teams."""

    def setUp(self):
        self.match=dict(matchId="synthetic",matchUrl="https://example.invalid",
                        teamAnchors={"Alpha":"p0","Beta":"p5"},expectedScore={"Alpha":2,"Beta":0})

    def test_join_preserves_team_across_reset_ticks_and_side_switch(self):
        merged,summary=merge_match([part(1),part(2,True)],self.match)
        self.assertEqual({"Alpha":2,"Beta":0},summary["score"])
        self.assertEqual({"T":1,"CT":1},summary["sideWins"])
        self.assertEqual(0,summary["overtimeRounds"])
        self.assertEqual({"Alpha"},{p["team"] for p in merged["players"] if p["player_id"]=="100"})

    def test_ot_is_counter_based_and_partition_keeps_events(self):
        parts=[part(i) for i in range(1,26)]
        match=dict(self.match,expectedScore={"Alpha":25,"Beta":0})
        merged,summary=merge_match(parts,match)
        self.assertEqual(1,summary["overtimeRounds"])
        ot=subset(merged,True,24)
        self.assertEqual(["25"],[r["round_number"] for r in ot["rounds"]])
        self.assertEqual(10,len(ot["players"]))
        self.assertEqual(1,len(ot["kills"]))

    def test_gap_overlap_and_wrong_order_fail(self):
        for nums in ((1,3),(1,1),(2,1)):
            with self.subTest(nums=nums),self.assertRaisesRegex(ValueError,"gap|Duplicate"):
                merge_match([part(n) for n in nums],self.match)

    def test_overlap_with_different_hash_also_fails(self):
        a,b=part(1),part(1)
        b["source"]["demoSha256"]="f"*64
        with self.assertRaisesRegex(ValueError,"overlap"):
            merge_match([a,b],self.match)

    def test_wrong_score_or_provenance_fails(self):
        with self.assertRaisesRegex(ValueError,"score"):
            merge_match([part(1)],self.match)
        b=part(2);b["source"]["gameBuild"]="other"
        with self.assertRaisesRegex(ValueError,"provenance"):
            merge_match([part(1),b],self.match)

    def test_swapped_roster_membership_fails(self):
        b=part(2)
        b["players"][0]["player_id"]="new-player"
        with self.assertRaisesRegex(ValueError,"substitution"):
            merge_match([part(1),b],self.match)
