"""Compare independently reduced J series with the audited D6 Mirage cohort.

Values are descriptive until map geometry and cohort definitions match. New acceptance
exports include post-buy gear snapshots; older exports cannot pass the loadout filter.
"""
import argparse
import gzip
import json
from pathlib import Path

from .calibration_reference import measurements
from .full_match import reduce_events, verify

TIERS = {
    "kast": "T1", "survival": "T1", "traded_death_rate": "T1",
    "multikill_player_round_rate": "T1", "opening_mean_seconds": "T1",
    "adr_gun": "T3", "duration_mean_seconds": "T3", "plant_rate": "T3",
    "ct_win_rate": "T3",
}


def capability_flags(loadouts=False):
    """Declare observed J capabilities without inferring gear from cash changes."""
    return dict(round_lifecycle=True, economy_ledger=True, armor_mechanics=True,
                round_start_armor=loadouts, round_start_primary=loadouts,
                physical_shots=False, discrete_hitgroups=False,
                walking_state=False, official_map_geometry=False)


def eligible_round(index, rounds_per_half):
    """Match the reference's regulation and opening pistol-round exclusions."""
    return 0 <= index < 2 * rounds_per_half and index not in (0, rounds_per_half)


def filter_by_loadout(rounds, path, expected_completed=None):
    """Keep only rounds where all ten post-buy players had armor and a rifle/sniper."""
    artifact = json.loads(path.read_text())
    if artifact.get("schemaVersion") != 1 or not isinstance(artifact.get("rounds"), list):
        raise ValueError("Unsupported round-loadout evidence")
    snapshots = {}
    for snapshot in artifact["rounds"]:
        key = (snapshot["mapIndex"], snapshot["roundIndex"])
        players = snapshot["players"]
        if key in snapshots or len(players) != 10 or len({p["player"] for p in players}) != 10:
            raise ValueError("Duplicate round or invalid player identity in loadout evidence")
        snapshots[key] = players
    if expected_completed is not None and len(snapshots) != expected_completed:
        raise ValueError("Loadout snapshot count differs from completed rounds")
    selected = []
    for round_ in rounds:
        key = (round_["map_index"], round_["round_index"])
        if key not in snapshots:
            raise ValueError("Missing post-buy gear for selected round")
        players = snapshots[key]
        if all(isinstance(p["armor"], int) and p["armor"] > 0 and p["primary"] and
               p["primaryCategory"] in ("RIFLE", "SNIPER") for p in players):
            selected.append(round_)
    return selected


def project_round(reduced, events, completed_tick):
    """Project raw J facts into the same metric shape used by the D6 reducer."""
    context = reduced["context"]
    start = context["startTick"]
    teams = {p["id"]["value"]: p["team"]["value"] for p in reduced["players"]}
    openings = []
    for event in events:
        if event["type"] not in ("Kill", "FireKill"):
            continue
        data = event["data"]
        attacker = data["killer" if event["type"] == "Kill" else "thrower"]["value"]
        victim = data["victim"]["value"]
        if teams[attacker] != teams[victim]:
            openings.append(data["tickIndex"])
    rows = []
    for p in reduced["players"]:
        survived = p["survived"]
        rows.append(dict(deaths=int(not survived), kast=bool(p["enemyKills"] or p["assists"] or
                                                   survived or p["tradedDeath"]),
                         survived=survived, traded=p["tradedDeath"],
                         kills=p["enemyKills"], gun_damage=p["enemyFirearmDamage"]))
    return dict(round_index=context["roundIndex"], map_index=context["mapIndex"],
                players=rows, opening_time=(openings[0] - start) / 10 if openings else None,
                duration_s=(completed_tick - start) / 10,
                planted=any(e["type"] == "BombPlanted" for e in events),
                winner_side=reduced["outcome"]["winner"])


def comparison_rows(sim, reference, flags):
    """Expose both values while refusing verdicts for unmatched cohorts or missing inputs."""
    matched = all(flags[k] for k in ("round_start_armor", "round_start_primary",
                                     "official_map_geometry"))
    rows = []
    for key, tier in TIERS.items():
        value = sim.get(key)
        target = reference["metrics"].get(key)
        interval = reference["ci95"].get(key)
        rows.append(dict(metric=key, tier=tier, simulation=value, reference=target,
                         referenceCi95=interval,
                         verdict="N/A (missing input)" if value is None or target is None else
                                 "N/A (cohort unmatched)" if not matched else
                                 "N/A (no predeclared J acceptance rule)"))
    return rows


def unsupported_metrics():
    """Keep unobservable J shot and movement metrics absent rather than zero-valued."""
    return {key: dict(simulation=None, verdict="N/A (unsupported)") for key in (
        "physical_shot_count", "discrete_head_hit_share", "walking_conditioned_accuracy")}


def measure_for_comparison(rounds):
    """Keep an empty matched cohort undefined rather than manufacturing zero metrics."""
    return measurements(rounds) if rounds else {key: None for key in TIERS}


def series_rounds(directory):
    """Verify a completed J series and project each raw lifecycle interval."""
    evidence = verify(directory)
    if evidence["aborted"]:
        raise ValueError("Aborted J series cannot enter comparison")
    rounds, current, index = [], None, 0
    with gzip.open(directory / "events.jsonl.gz", "rt", encoding="utf-8") as stream:
        header = json.loads(next(stream))
        rounds_per_half = header["format"]["regulationRoundsPerHalf"]
        events = [json.loads(line) for line in stream]
    reduced, _ = reduce_events(header, events)
    reduced = reduced["rounds"]
    for event in events:
        if event["type"] == "RoundLifecycle":
            kind = event["data"]["kind"]
            if kind == "STARTED":
                if current is not None:
                    raise ValueError("Nested J lifecycle")
                current = []
            elif kind == "COMPLETED":
                if current is None or index >= len(reduced):
                    raise ValueError("J lifecycle/reducer count differs")
                projected = project_round(reduced[index], current, event["data"]["tickIndex"])
                if eligible_round(projected["round_index"], rounds_per_half):
                    rounds.append(projected)
                index += 1
                current = None
            else:
                raise ValueError("Unexpected J lifecycle boundary")
        elif current is not None:
            current.append(event)
    if current is not None or index != len(reduced):
        raise ValueError("Incomplete J lifecycle projection")
    return rounds, evidence


def main():
    """Write a new auditable comparison report; never replace prior evidence."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cohort", type=Path, help="MatchAcceptance cohort directory")
    parser.add_argument("--reference", type=Path,
                        default=Path("data/calibration/2026-09-22-pre-j/reference.json"))
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    directories = sorted(args.cohort.glob("series-*"))
    if not directories:
        parser.error("No J series found")
    reference = json.loads(args.reference.read_text())
    all_rounds, verified, per_series = [], {}, []
    for directory in directories:
        rounds, evidence = series_rounds(directory)
        per_series.append((directory, rounds, evidence))
        verified[directory.name] = dict(eventHash=evidence["eventHash"],
                                        completedRounds=evidence["completedRounds"])
    have_loadouts = all((directory / "round-loadouts.json").is_file() for directory in directories)
    before_loadout = sum(len(rounds) for _, rounds, _ in per_series)
    for directory, rounds, evidence in per_series:
        all_rounds.extend(filter_by_loadout(rounds, directory / "round-loadouts.json",
                                           evidence["completedRounds"]) if have_loadouts else rounds)
    flags = capability_flags(have_loadouts)
    values = measure_for_comparison(all_rounds)
    report = dict(schemaVersion=1, purpose="Gate 3 D6 diagnostic comparison",
                  reference=str(args.reference), referenceRounds=reference["rounds"],
                  referenceClusters=reference["clusters"], simulationSeries=len(directories),
                  simulationCompletedRounds=sum(v["completedRounds"] for v in verified.values()),
                  simulationRoundsBeforeLoadout=before_loadout,
                  simulationRounds=len(all_rounds),
                  simulationFilter="Regulation, excluding each half's opening round; all ten with armor and rifle/sniper post-buy."
                  if have_loadouts else "Regulation only; exclude opening round of each half. Armor/primary match unavailable.",
                  capabilityFlags=flags,
                  comparison=comparison_rows(values, reference, flags),
                  unavailableMetrics=unsupported_metrics(), verifiedSeries=verified,
                  limitations=["Reference: 96 regulation Mirage rounds with all ten players armored and carrying a rifle/sniper at exact freeze end.",
                               "Post-buy J gear snapshots exist for every series." if have_loadouts else
                               "Older J evidence has no post-buy armor or primary inventory; its rounds cannot be filtered to that cohort.",
                               "Post-buy gear is observed before the tactical round starts, not a purchase-intent label.",
                               "Diagnostic bundled maps have different geometry from Mirage; timing, kills, side wins and plants are map-dependent.",
                               "J fire kills count in K/D but are excluded from firearm trades; physical shots and discrete hitgroups remain unavailable.",
                               "No coefficient fit or match verdict is authorized from these unmatched values."])
    with args.out.open("x", encoding="utf-8") as stream:
        json.dump(report, stream, indent=2, allow_nan=False)
        stream.write("\n")
    print(f"Compared {len(all_rounds)} J rounds from {len(directories)} verified series; verdicts remain gated.")


if __name__ == "__main__":
    main()
