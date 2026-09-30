"""Gate 4 full-match facts with explicit denominators and missing capabilities.

Only event and post-buy snapshot observations enter this reducer. The upstream
full-match verifier checks canonical hashes, Java totals, score and economy first.
"""
import gzip
import json
from pathlib import Path
import random

from .full_match import verify


def _key(context):
    return context["mapIndex"], context["roundIndex"]


def _ratio(numerator, denominator):
    return numerator / denominator if denominator else None


def round_facts(events, loadouts, roster, regulation_rounds_per_half):
    """Reduce ordered raw events and exact post-buy snapshots to round observations."""
    if regulation_rounds_per_half <= 0:
        raise ValueError("regulation_rounds_per_half must be positive")
    snapshots = {}
    for snapshot in loadouts:
        key = snapshot["mapIndex"], snapshot["roundIndex"]
        players = snapshot["players"]
        if key in snapshots or len(players) != len(roster) or {p["player"] for p in players} != set(roster):
            raise ValueError("Duplicate or invalid loadout snapshot")
        snapshots[key] = players

    spending = {}
    spending_side = {}
    purchases = {}
    for event in events:
        if event["type"] != "EconomyAdjusted":
            continue
        entry = event["data"]["entry"]
        if entry["reason"] != "PURCHASE":
            continue
        key = _key(entry["context"])
        if entry["appliedDelta"] > 0:
            raise ValueError("Purchase credited money")
        spending[key] = spending.get(key, 0) - entry["appliedDelta"]
        sides = entry["context"]["sides"]
        team = entry["team"]["value"]
        side = ("T" if team == sides["terrorists"]["value"] else
                "CT" if team == sides["counterTerrorists"]["value"] else None)
        if side is None:
            raise ValueError("Purchase team is not assigned a round side")
        spending_side[key, side] = spending_side.get((key, side), 0) - entry["appliedDelta"]
        purchases[key] = purchases.get(key, 0) + 1

    rows, current, score, last_winner = [], None, {}, {}
    for event in events:
        kind, data = event["type"], event["data"]
        if kind == "RoundLifecycle" and data["kind"] == "STARTED":
            if current is not None:
                raise ValueError("Nested round")
            context = data["context"]
            key = _key(context)
            if key not in snapshots:
                raise ValueError("Missing loadout snapshot")
            side_teams = {side: context["sides"][name]["value"] for side, name in
                          (("T", "terrorists"), ("CT", "counterTerrorists"))}
            map_score = score.setdefault(key[0], {team: 0 for team in side_teams.values()})
            previous = last_winner.get(key[0])
            current = dict(mapIndex=key[0], roundIndex=key[1], startTick=context["startTick"],
                           scoreBefore=dict(map_score), sides=side_teams,
                           previousWinnerTeam=previous,
                           lossRecoveryEligible=int(previous is not None), loserRecovered=0,
                           isOvertime=key[1] >= 2 * regulation_rounds_per_half,
                           postBuyArmoredRiflePlayers=sum(p["armor"] > 0 and
                               p["primaryCategory"] in ("RIFLE", "SNIPER") for p in snapshots[key]),
                           tArmoredRiflePlayers=sum(roster[p["player"]] == side_teams["T"] and
                               p["armor"] > 0 and p["primaryCategory"] in ("RIFLE", "SNIPER")
                               for p in snapshots[key]),
                           ctArmoredRiflePlayers=sum(roster[p["player"]] == side_teams["CT"] and
                               p["armor"] > 0 and p["primaryCategory"] in ("RIFLE", "SNIPER")
                               for p in snapshots[key]),
                           purchaseSpend=spending.get(key, 0), purchaseEvents=purchases.get(key, 0),
                           tPurchaseSpend=spending_side.get((key, "T"), 0),
                           ctPurchaseSpend=spending_side.get((key, "CT"), 0),
                           openingObserved=0, openingSecondsTotal=0,
                           plantEligible=0, defused=0, ctWin=0, flashThrows=0,
                           enemyFlashExposureEvents=0, smokeThrows=0,
                           effectiveSmokeOcclusion=None, distinctUsefulFlashThrows=None,
                           survivorEquipment=None, armorAtImpact=None, pressureContext=None)
        elif kind == "RoundLifecycle" and data["kind"] == "COMPLETED":
            if current is None or _key(data["context"]) != (current["mapIndex"], current["roundIndex"]):
                raise ValueError("Unpaired round completion")
            if "winnerSide" not in current:
                raise ValueError("Round has no outcome")
            current["durationSeconds"] = (data["tickIndex"] - current["startTick"]) / 10
            winner_team = current["sides"][current["winnerSide"]]
            current["loserRecovered"] = int(current["lossRecoveryEligible"] and
                                            winner_team != current["previousWinnerTeam"])
            score[current["mapIndex"]][winner_team] += 1
            last_winner[current["mapIndex"]] = winner_team
            current.pop("startTick")
            current.pop("sides")
            current.pop("previousWinnerTeam")
            rows.append(current)
            current = None
        elif current is not None:
            if kind in ("Kill", "FireKill") and not current["openingObserved"]:
                current["openingObserved"] = 1
                current["openingSecondsTotal"] = (data["tickIndex"] - current["startTick"]) / 10
            if kind == "BombPlanted":
                current["plantEligible"] = 1
            elif kind == "UtilityThrown":
                if data["kind"] == "FLASH":
                    current["flashThrows"] += 1
                elif data["kind"] == "SMOKE":
                    current["smokeThrows"] += 1
            elif kind == "PlayerBlinded":
                thrower, victim = data["thrower"]["value"], data["victim"]["value"]
                if roster[thrower] != roster[victim]:
                    current["enemyFlashExposureEvents"] += 1
            elif kind == "RoundEnded":
                outcome = data["outcome"]
                current["winnerSide"] = outcome["winner"]
                current["outcomeReason"] = outcome["reason"]
                current["ctWin"] = int(outcome["winner"] == "CT")
                current["defused"] = int(outcome["reason"] == "BOMB_DEFUSED")
                if current["defused"] and not current["plantEligible"]:
                    raise ValueError("Defuse without plant")
    if current is not None or len(rows) != len(snapshots):
        raise ValueError("Incomplete rounds or unmatched loadout snapshots")
    return rows


def measure_series(series_dir: Path):
    """Verify one exported series, then compute its round observations."""
    series_dir = Path(series_dir)
    checked = verify(series_dir, include_rounds=True)
    if checked["aborted"]:
        raise ValueError("Aborted series cannot enter Gate 4 comparison")
    with gzip.open(series_dir / "events.jsonl.gz", "rt", encoding="utf-8") as stream:
        header = json.loads(next(stream))
        events = [json.loads(line) for line in stream]
    loadouts = json.loads((series_dir / "round-loadouts.json").read_text(encoding="utf-8"))
    if loadouts.get("schemaVersion") != 1:
        raise ValueError("Unsupported loadout snapshot schema")
    roster = {p["player"]: p["team"] for p in header["roster"]}
    rows = round_facts(events, loadouts["rounds"], roster,
                       header["format"]["regulationRoundsPerHalf"])
    if len(rows) != checked["completedRounds"]:
        raise ValueError("Measured round count differs from verified series")
    independently_reduced = {(r["context"]["mapIndex"], r["context"]["roundIndex"]): r
                             for r in checked["verifiedRounds"]}
    if len(independently_reduced) != len(rows) or set(independently_reduced) != {
            (r["mapIndex"], r["roundIndex"]) for r in rows}:
        raise ValueError("Verified player rounds differ from measured rounds")
    for row in rows:
        players = independently_reduced[row["mapIndex"], row["roundIndex"]]["players"]
        row.update(playerRounds=len(players), survivors=sum(p["survived"] for p in players),
                   deaths=sum(not p["survived"] for p in players),
                   tradedDeaths=sum(p["tradedDeath"] for p in players),
                   enemyFirearmDamage=sum(p["enemyFirearmDamage"] for p in players))
    return dict(series=series_dir.name, eventHash=checked["eventHash"], rounds=rows)


def aggregate_series(rows, bootstrap_samples=2000, bootstrap_seed=20260929):
    """Aggregate eligible numerators and resample complete series for intervals."""
    if not rows or bootstrap_samples < 0 or len({row["series"] for row in rows}) != len(rows):
        raise ValueError("Need unique series and nonnegative bootstrap count")
    grouped = {"all": rows}
    map_indexes = sorted({round_["mapIndex"] for row in rows for round_ in row["rounds"]})
    for map_index in map_indexes:
        grouped[f"map-{map_index}"] = [dict(series=row["series"], rounds=[r for r in row["rounds"]
                                      if r["mapIndex"] == map_index]) for row in rows
                                      if any(r["mapIndex"] == map_index for r in row["rounds"])]
    for label, lower, upper in (("gear-0-1", 0, 1), ("gear-2-5", 2, 5),
                                ("gear-6-9", 6, 9), ("gear-10", 10, 10)):
        selected = [dict(series=row["series"], rounds=[r for r in row["rounds"]
                    if lower <= r["postBuyArmoredRiflePlayers"] <= upper]) for row in rows]
        grouped[label] = [row for row in selected if row["rounds"]]

    definitions = {"plantRate": ("plantEligible", None),
                   "defuseGivenPlant": ("defused", "plantEligible"),
                   "ctWinRate": ("ctWin", None),
                   "tWinRate": ("tWin", None),
                   "durationMeanSeconds": ("durationSeconds", None),
                   "overtimeRoundRate": ("isOvertime", None),
                   "fullBuyProxyRate": ("fullBuyProxy", None),
                   "lossRecoveryRate": ("loserRecovered", "lossRecoveryEligible"),
                   "purchaseSpendMean": ("purchaseSpend", None),
                   "tPurchaseSpendMean": ("tPurchaseSpend", None),
                   "ctPurchaseSpendMean": ("ctPurchaseSpend", None),
                   "tArmoredRiflePlayersMean": ("tArmoredRiflePlayers", None),
                   "ctArmoredRiflePlayersMean": ("ctArmoredRiflePlayers", None),
                   "purchaseEventsPerRound": ("purchaseEvents", None),
                   "flashThrowsPerRound": ("flashThrows", None),
                   "enemyFlashExposureEventsPerRound": ("enemyFlashExposureEvents", None),
                   "smokeThrowsPerRound": ("smokeThrows", None)}
    definitions.update({"openingMeanSeconds": ("openingSecondsTotal", "openingObserved"),
                        "survivalRate": ("survivors", "playerRounds"),
                        "tradedDeathRate": ("tradedDeaths", "deaths"),
                        "enemyGunDamagePerPlayerRound": ("enemyFirearmDamage", "playerRounds")})

    def counts(group, field, denominator_field):
        rounds = [round_ for series in group for round_ in series["rounds"]]
        numerator = sum(int(round_["postBuyArmoredRiflePlayers"] == 10)
                        if field == "fullBuyProxy" else 1 - round_["ctWin"]
                        if field == "tWin" else round_[field] for round_ in rounds)
        denominator = sum(round_[denominator_field] for round_ in rounds) if denominator_field else len(rounds)
        return numerator, denominator

    output = dict(unit="series", seriesUnits=len(rows), bootstrapSamples=bootstrap_samples)
    rng = random.Random(bootstrap_seed)
    for name, group in grouped.items():
        if not group:
            continue
        output[name] = dict(seriesUnits=len(group)) if name != "all" else {}
        for metric, (field, denominator_field) in definitions.items():
            numerator, denominator = counts(group, field, denominator_field)
            # A bootstrap draw repeats complete series. Cache each series' two
            # sufficient totals so resampling never rebuilds its round list.
            series_totals = [counts([series], field, denominator_field) for series in group]
            values = []
            for _ in range(bootstrap_samples):
                sampled = [series_totals[rng.randrange(len(group))] for _ in group]
                n = sum(pair[0] for pair in sampled)
                d = sum(pair[1] for pair in sampled)
                if d:
                    values.append(n / d)
            values.sort()
            output[name][metric] = dict(numerator=numerator, denominator=denominator,
                                         value=_ratio(numerator, denominator))
            if len(group) > 1 and values:
                output[name][metric]["ci95"] = [values[int(.025 * (len(values) - 1))],
                                                    values[int(.975 * (len(values) - 1))]]
            else:
                output[name][metric]["ci95"] = None
    return output
