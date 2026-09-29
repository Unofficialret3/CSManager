"""Hand-calculated boundaries and live J-series reconciliation, independent of Java totals."""
import copy
import gzip
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from .full_match import aggregate, compare, reduce_events, reduce_round, verify

ROOT = Path(__file__).resolve().parents[2]
ROSTER = {1: "alpha", 2: "alpha", 3: "bravo", 4: "bravo"}
CONTEXT = dict(mapIndex=0, roundIndex=0, startTick=0,
               sides=dict(terrorists={"value": "alpha"}, counterTerrorists={"value": "bravo"}))
RATING = dict(killWeight=.4, damageWeight=.4, survivalWeight=.2,
              killReference=1., damageReference=100., survivalReference=1.)


def event(event_type, tick, **values):
    """Small hand-authored neutral event, not derived from the Java reducer."""
    return dict(type=event_type, data=dict(tickIndex=tick, **values))


def damage(attacker, victim, amount, tick=1, fire=False):
    return event("FireDamage" if fire else "Damage", tick,
                 **{"thrower" if fire else "attacker": {"value": attacker}},
                 victim={"value": victim}, amount=amount)


def kill(attacker, victim, tick, fire=False):
    return event("FireKill" if fire else "Kill", tick,
                 **{"thrower" if fire else "killer": {"value": attacker}}, victim={"value": victim})


def end(winner="T"):
    return event("RoundEnded", 200, outcome=dict(winner=winner, reason="ELIMINATION"))


class FullMatchReducerTest(unittest.TestCase):
    def test_assist_threshold_fire_exclusion_and_friendly_damage(self):
        rows = reduce_round(CONTEXT, [damage(1, 3, 19), damage(1, 3, 1), damage(1, 4, 19.99),
                                     damage(2, 4, 80, fire=True), damage(1, 2, 7),
                                     kill(2, 3, 10), kill(2, 4, 20), end()], ROSTER)["players"]
        self.assertEqual(rows[0]["assists"], 1)
        self.assertAlmostEqual(rows[0]["enemyFirearmDamage"], 39.99)
        self.assertEqual(rows[0]["friendlyFirearmDamage"], 7)
        self.assertEqual(rows[1]["enemyFireDamage"], 80)
        self.assertEqual(rows[1]["enemyKills"], 2)

    def test_trade_inclusive_boundary_and_fire_kill_not_tradeable(self):
        for gap, expected in [(50, True), (51, False)]:
            rows = reduce_round(CONTEXT, [kill(3, 1, 10), kill(2, 3, 10 + gap), end()], ROSTER)["players"]
            self.assertEqual(rows[0]["tradedDeath"], expected)
        rows = reduce_round(CONTEXT, [kill(3, 1, 10, fire=True), kill(2, 3, 20), end()], ROSTER)["players"]
        self.assertFalse(rows[0]["tradedDeath"])
        self.assertEqual(rows[2]["enemyKills"], 1)
        self.assertFalse(rows[0]["survived"])

    def test_clutch_multikill_and_side_swap_use_persistent_teams(self):
        events = [kill(3, 1, 1), kill(2, 3, 2), kill(2, 4, 3), end()]
        first = reduce_round(CONTEXT, events, ROSTER)
        swapped = copy.deepcopy(CONTEXT)
        swapped["roundIndex"] = 1
        swapped["sides"]["terrorists"], swapped["sides"]["counterTerrorists"] = swapped["sides"]["counterTerrorists"], swapped["sides"]["terrorists"]
        second = reduce_round(swapped, events[:-1] + [end("CT")], ROSTER)
        for row in (first["players"][1], second["players"][1]):
            self.assertEqual(row["clutchOpponents"], 2)
            self.assertTrue(row["clutchWon"])
        total = aggregate([first, second], RATING)[1]
        self.assertEqual(total["multiKillHistogram"], {"2": 2})
        self.assertEqual(total["clutchWins"], 2)
        self.assertEqual(total["roundsPlayed"], 2)
        self.assertAlmostEqual(total["rating"], 1.0)  # 0.4*2 kills + 0.2*survival

    def test_teamkill_does_not_award_assist_or_enemy_kill(self):
        rows = reduce_round(CONTEXT, [damage(2, 1, 80), kill(2, 1, 3), end("CT")], ROSTER)["players"]
        self.assertEqual(rows[1]["teamKills"], 1)
        self.assertEqual(rows[1]["enemyKills"], 0)
        self.assertFalse(rows[1]["clutchWon"])

    def test_signed_ledger_resets_caps_and_aborted_tail(self):
        header = dict(roster=[dict(player=p, team=t) for p, t in ROSTER.items()], rating=RATING,
                      format=dict(regulationRoundsPerHalf=12), aborted=True,
                      balances=[dict(player=1, balance=800)])
        def ledger(tick, reason, nominal, applied, balance):
            return event("EconomyAdjusted", tick, entry=dict(player={"value": 1}, team={"value": "alpha"},
                         reason=reason, nominalDelta=nominal, appliedDelta=applied, balance=balance))
        events = [ledger(0, "RESET", 800, 800, 800), ledger(0, "PURCHASE", -200, -200, 600),
                  ledger(0, "WIN", 3250, 100, 700), ledger(0, "TEAM_KILL", -300, -300, 400),
                  ledger(0, "RESET", -200, -200, 200), ledger(0, "RESET", 600, 600, 800),
                  event("RoundLifecycle", 0, kind="STARTED", context=CONTEXT), end(),
                  event("RoundLifecycle", 200, kind="COMPLETED", context=CONTEXT),
                  event("RoundLifecycle", 200, kind="STARTED", context=CONTEXT),
                  event("RoundLifecycle", 201, kind="ABORTED", context=CONTEXT)]
        actual, diagnostics = reduce_events(header, events)
        self.assertEqual(len(actual["rounds"]), 1)
        self.assertEqual(actual["economy"][0]["totalAwards"], 1500)
        self.assertEqual(actual["economy"][0]["totalSpend"], 200)
        self.assertEqual(actual["economy"][0]["endBalance"], 800)
        self.assertEqual(diagnostics["negativeResets"], 1)
        self.assertEqual(diagnostics["cappedAwards"], 1)
        # The ledger must include debit/reset deltas, not just awards minus spending.
        events[3]["data"]["entry"]["appliedDelta"] = 0
        with self.assertRaisesRegex(ValueError, "Ledger arithmetic"):
            reduce_events(header, events)

    def test_unknown_player_duplicate_death_and_mismatched_metrics_fail(self):
        for events in ([kill(9, 1, 1), end()], [kill(3, 1, 1), kill(4, 1, 2), end()]):
            with self.assertRaises(ValueError):
                reduce_round(CONTEXT, events, ROSTER)
        with self.assertRaises(AssertionError):
            compare({"rating": 1.}, {"rating": 1.00001})


class FullMatchGoldenTest(unittest.TestCase):
    def test_active_pool_wrapper_freezes_content_and_reconciles_series(self):
        """A selected active pool must be the pool actually run and content-addressed."""
        self.assertTrue((ROOT / "batch/build/install/batch/lib").exists(), "Run ./gradlew :batch:installDist first")
        with tempfile.TemporaryDirectory() as temporary:
            out = Path(temporary) / "gate4"
            completed = subprocess.run([sys.executable, "-m", "tools.refstats.run_match_acceptance",
                                        str(out), "--count", "1", "--seed", "4204000000",
                                        "--pool", "data/match-pools/active-v1.json",
                                        "--best-of", "1", "--force-map", "Map4"],
                                       cwd=ROOT, capture_output=True, text=True, timeout=240)
            self.assertEqual(completed.returncode, 0, completed.stdout + completed.stderr)
            manifest = json.loads((out / "manifest.json").read_text(encoding="utf-8"))
            pool = ROOT / "data/match-pools/active-v1.json"
            self.assertEqual(manifest["protocol"]["pool"], "data/match-pools/active-v1.json")
            self.assertEqual(manifest["protocol"]["bestOf"], 1)
            self.assertEqual(manifest["protocol"]["forceMap"], "Map4")
            self.assertEqual(manifest["contentSha256"]["data/match-pools/active-v1.json"],
                             hashlib.sha256(pool.read_bytes()).hexdigest())
            self.assertIn("data/maps/Map1.json", manifest["contentSha256"])
            self.assertEqual(len(json.loads((out / "python-verification.json").read_text(encoding="utf-8"))), 1)
            from .gate4_control import capture_spatial_arm, report
            arm = {"name": "gate4", "bestOf": 1, "forceMap": "Map4",
                   "firstSeed": 4204000000, "count": 1}
            spatial = capture_spatial_arm(Path(temporary), arm,
                                          "data/match-pools/active-v1.json")
            self.assertEqual(len(spatial), 1)
            self.assertEqual(spatial[0]["eventHash"],
                             json.loads((out / "cohort/signatures.json").read_text())[0]["eventHash"])
            control = {"schemaVersion": 1, "pool": "data/match-pools/active-v1.json", "arms": [arm]}
            (Path(temporary) / "CONTROL.json").write_text(json.dumps(control), encoding="utf-8")
            measured = report(Path(temporary), control)
            self.assertEqual(measured["arms"]["gate4"]["series"], 1)
            self.assertGreater(measured["arms"]["gate4"]["spatial"]["rounds"], 0)
            invalid = Path(temporary) / "invalid-forced-map"
            rejected = subprocess.run([sys.executable, "-m", "tools.refstats.run_match_acceptance",
                                       str(invalid), "--pool", "data/match-pools/active-v1.json",
                                       "--best-of", "1", "--force-map", "Mirage"],
                                      cwd=ROOT, capture_output=True, text=True)
            self.assertNotEqual(rejected.returncode, 0)
            self.assertFalse(invalid.exists())

    def test_live_java_series_and_corruption_rejection(self):
        """Requires installed distribution; one real BO3 also checks parallel and replay paths."""
        libs = ROOT / "batch/build/install/batch/lib"
        self.assertTrue(libs.exists(), "Run ./gradlew :batch:installDist first")
        java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
        with tempfile.TemporaryDirectory() as temporary:
            cohort = Path(temporary) / "cohort"
            completed = subprocess.run([java, "-Xmx768m", "-cp", str(libs / "*"),
                            "io.github.unofficialret3.cssim.batch.MatchAcceptance", str(cohort), "1", "1101099998"],
                           cwd=ROOT, capture_output=True, text=True, timeout=240)
            self.assertEqual(completed.returncode, 0, completed.stdout + completed.stderr)
            directory = cohort / "series-0001"
            result = verify(directory)
            self.assertFalse(result["aborted"])
            self.assertGreater(result["completedRounds"], 24)
            self.assertGreater(result["diagnostics"]["negativeResets"], 0)
            expected_file = directory / "java-statistics.json"
            expected = json.loads(expected_file.read_text(encoding="utf-8"))
            expected["players"][0]["enemyKills"] += 1
            expected_file.write_text(json.dumps(expected), encoding="utf-8")
            with self.assertRaises(AssertionError):
                verify(directory)
            expected["players"][0]["enemyKills"] -= 1
            expected_file.write_text(json.dumps(expected), encoding="utf-8")
            raw = directory / "events.jsonl.gz"
            with gzip.open(raw, "rt", encoding="utf-8") as stream:
                lines = stream.readlines()
            # A projection error cannot be concealed by unchanged final engine balances.
            for i, line in enumerate(lines[1:], 1):
                row = json.loads(line)
                if row["type"] == "EconomyAdjusted":
                    row["data"]["entry"]["appliedDelta"] += 1
                    lines[i] = json.dumps(row) + "\n"
                    break
            with gzip.open(raw, "wt", encoding="utf-8") as stream:
                stream.writelines(lines)
            with self.assertRaisesRegex(ValueError, "Ledger arithmetic"):
                verify(directory)
