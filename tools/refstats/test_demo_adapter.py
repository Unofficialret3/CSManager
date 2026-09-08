"""Demo normalization tests use explicit parser-shaped data, not invented reference targets."""
import copy
import unittest
import sys
import tempfile
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch
from .extract_demos import normalize, distance, extract
from .metrics import compute


def parser_fixture():
    """A complete live round with a clipped lethal hit and ten freeze snapshots."""
    source=dict(schemaVersion=1,source="demo",demoSha256="a"*64,map="de_mirage",tickRate=64,sampleKind="parser-test")
    snapshots=[dict(tick=64,steamid=str(100+i),team_num=2 if i<5 else 3,is_alive=True,name="p%d"%i,
                    armor_value=100,health=100,has_helmet=True,current_equip_value=5000) for i in range(10)]
    base=dict(tick=128,is_warmup_period=False,total_rounds_played=0,attacker_steamid="100",user_steamid="105",
              attacker_team_num=2,user_team_num=3,weapon="ak47",attacker_X=0,attacker_Y=0,attacker_Z=0,user_X=300,user_Y=400,user_Z=0)
    tables=dict(round_freeze_end=[dict(tick=64,total_rounds_played=0,is_warmup_period=False)],
                round_end=[dict(tick=192,total_rounds_played=0,is_warmup_period=False,winner=2,reason=9)],
                weapon_fire=[dict(tick=128,user_steamid="100",weapon="weapon_ak47",is_warmup_period=False)],
                player_hurt=[dict(base,dmg_health=150,dmg_armor=5,armor=95,health=0,hitgroup="head")],
                player_death=[dict(base,headshot=True)])
    return tables,snapshots,source


class DemoAdapterTest(unittest.TestCase):
    """Capping, provenance, missing observations and side/ID preservation."""

    def test_normalizes_complete_round_without_faking_shot_targets(self):
        tables,snapshots,source=parser_fixture()
        actual=normalize(tables,snapshots,source)
        self.assertEqual("100",actual["damages"][0]["attacker_id"])
        self.assertEqual(100,float(actual["damages"][0]["amount_health"]))
        self.assertEqual(500,float(actual["damages"][0]["distance"]))
        self.assertEqual("true",actual["damages"][0]["victim_armored"])
        self.assertEqual("",actual["shots"][0]["hit"])
        self.assertEqual("",actual["shots"][0]["distance"])
        self.assertEqual(2,float(actual["rounds"][0]["duration_s"]))
        self.assertEqual(1,compute(actual)["players"][0]["kills_per_round"])

    def test_rejects_incomplete_roster_and_warmup(self):
        tables,snapshots,source=parser_fixture()
        with self.assertRaisesRegex(ValueError,"No complete rounds"):
            normalize(tables,snapshots[:-1],source)
        tables["round_freeze_end"][0]["is_warmup_period"]=True
        with self.assertRaisesRegex(ValueError,"No complete rounds"):
            normalize(tables,snapshots,source)

    def test_world_death_does_not_create_enemy_kill(self):
        tables,snapshots,source=parser_fixture()
        tables["player_hurt"]=[]
        tables["player_death"][0]["attacker_steamid"]=None
        actual=compute(normalize(tables,snapshots,source))
        self.assertEqual(0,sum(p["kills_per_round"] for p in actual["players"]))
        self.assertEqual(1,sum(p["deaths_per_round"] for p in actual["players"]))

    def test_genuine_no_fire_round_is_not_dropped(self):
        tables,snapshots,source=parser_fixture()
        tables["weapon_fire"]=[];tables["player_hurt"]=[];tables["player_death"]=[]
        actual=normalize(tables,snapshots,source)
        self.assertEqual(1,len(actual["rounds"]))
        self.assertIsNone(compute(actual)["teams"][0]["opening_win_rate"])

    def test_entity_derived_end_accepts_incremented_counter_and_string_winner(self):
        tables,snapshots,source=parser_fixture()
        tables["round_end"][0].update(total_rounds_played=1,winner="CT",reason="t_killed")
        actual=normalize(tables,snapshots,source)
        self.assertEqual("CT",actual["rounds"][0]["winner_side"])
        self.assertEqual("ELIMINATION",actual["rounds"][0]["end_reason"])

    def test_extraction_requests_derived_events_absent_from_discovery(self):
        tables,snapshots,source=parser_fixture()
        tables["round_end"][0].update(total_rounds_played=1,winner="T")
        frame=lambda rows: SimpleNamespace(to_dict=lambda orient: rows)
        def parse_events(names, **kwargs):
            self.assertIn("round_end",names)
            self.assertIn("round_start",names)
            return [(name,frame(rows)) for name,rows in tables.items() if name in names]
        parser=SimpleNamespace(parse_header=lambda: {"map_name":"de_mirage","patch_version":"test"},
            list_game_events=lambda: [name for name in tables if name!="round_end"],
            parse_events=parse_events,parse_ticks=lambda *args,**kwargs: frame(snapshots))
        with tempfile.TemporaryDirectory() as tmp, patch.dict(sys.modules,{"demoparser2":SimpleNamespace(DemoParser=lambda path:parser)}), patch("importlib.metadata.version",return_value="0.42.0"):
            demo=Path(tmp)/"fixture.dem";demo.write_bytes(b"synthetic parser fixture")
            actual=extract(demo,Path(tmp)/"export",source)
            self.assertEqual(1,len(actual["rounds"]))

    def test_ambiguous_ends_are_rejected(self):
        tables,snapshots,source=parser_fixture()
        tables["round_end"].append(dict(tables["round_end"][0],tick=193))
        with self.assertRaisesRegex(ValueError,"No complete rounds"):
            normalize(tables,snapshots,source)

    def test_next_round_end_cannot_complete_previous_round(self):
        tables,snapshots,source=parser_fixture()
        tables["round_freeze_end"].append(dict(tables["round_freeze_end"][0],tick=160))
        with self.assertRaisesRegex(ValueError,"No complete rounds"):
            normalize(tables,snapshots,source)

    def test_unknown_distance_is_not_zero(self):
        self.assertEqual("",distance({}))
