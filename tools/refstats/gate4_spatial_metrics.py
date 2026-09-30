"""Read-only Gate 4 spatial sidecar reduction with explicit observability limits."""
import gzip
import json
import math
from pathlib import Path


def classify_postplant(rows, approach_cells=2, window_ticks=100):
    """Classify two-or-more living CTs' first 10 seconds after an observed plant.

    The two-cell threshold is a declared displacement heuristic, not proof of
    tactical intent or visibility. A short recording stays unclassified.
    """
    rounds = [row for row in rows if row["kind"] == "round"]
    if len(rounds) != 1 or rounds[0].get("schemaVersion") != 1:
        raise ValueError("Expected exactly one version-1 round row")
    cell_size = rounds[0]["cellSize"]
    if cell_size <= 0 or approach_cells <= 0 or window_ticks <= 0:
        raise ValueError("Invalid spatial scale or threshold")
    players = [row for row in rows if row["kind"] == "player"]
    if any(row.get("schemaVersion") != 1 or row.get("routeQueries", 0) > 4 for row in players):
        raise ValueError("Invalid player schema or route budget")
    planted = [row for row in players if row["bombX"] is not None and row["bombY"] is not None]
    if not planted:
        return {"classification": "ineligible", "reason": "no_observed_plant"}
    plant_tick = min(row["tick"] for row in planted)
    ct = [row for row in planted if row["side"] == "CT" and row["tick"] >= plant_tick
          and row["tick"] <= plant_tick + window_ticks]
    initial = {row["player"]: row for row in ct if row["tick"] == plant_tick and row["alive"]}
    if len(initial) < 2:
        return {"classification": "ineligible", "reason": "fewer_than_two_living_ct_at_plant",
                "ctAtPlant": len(initial)}

    bomb = next(row for row in planted if row["tick"] == plant_tick)
    def distance(row):
        return math.hypot(row["x"] / cell_size - bomb["bombX"],
                          row["y"] / cell_size - bomb["bombY"])

    start = {player: distance(row) for player, row in initial.items()}
    all_postplant_ct = [row for row in planted if row["side"] == "CT" and row["tick"] >= plant_tick]
    full_minimum = math.inf
    full_minimum_by_player = dict(start)
    for row in all_postplant_ct:
        if not row["alive"]:
            continue
        measured = distance(row)
        full_minimum = min(full_minimum, measured)
        player = row["player"]
        if player in initial:
            full_minimum_by_player[player] = min(full_minimum_by_player[player], measured)
    final_tick = max(row["tick"] for row in all_postplant_ct)
    final_ct = {row["player"]: row for row in all_postplant_ct if row["tick"] == final_tick}
    if any(player not in final_ct for player in initial):
        raise ValueError("Missing final CT snapshot")
    minimum = dict(start)
    dead = set()
    last_tick = plant_tick
    for row in ct:
        player = row["player"]
        if player not in initial:
            continue
        last_tick = max(last_tick, row["tick"])
        if row["alive"]:
            minimum[player] = min(minimum[player], distance(row))
        else:
            dead.add(player)
    improvement = max(start[p] - minimum[p] for p in initial)
    if min(start.values()) <= approach_cells:
        classification = "already_close"
    elif improvement >= approach_cells:
        classification = "approached"
    elif len(dead) == len(initial) and improvement > 0:
        classification = "died_en_route"
    elif last_tick - plant_tick < window_ticks:
        classification = "unobserved_window"
    elif dead:
        classification = "death_without_proven_approach"
    else:
        classification = "no_approach"
    return {"classification": classification, "ctAtPlant": len(initial),
            "maxDistanceReductionCells": improvement,
            "minCtDistanceCells": min(minimum.values()),
            "anyCtWithinSixCells": min(minimum.values()) <= 6,
            "anyCtWithinSixCellsPostPlant": full_minimum <= 6,
            "maxDistanceReductionPostPlantCells": max(start[p] - full_minimum_by_player[p]
                                                      for p in initial),
            "ctAliveAtLastObservedTick": sum(row["alive"] for row in final_ct.values()),
            "allCtAtPlantDeadByLastTick": all(not final_ct[p]["alive"] for p in initial),
            "observedTicks": last_tick - plant_tick}


def measure_spatial(path):
    """Reduce one gzip sidecar by round, preserving unavailable spatial signals."""
    grouped = {}
    opener = gzip.open if str(path).endswith(".gz") else open
    with opener(Path(path), "rt", encoding="utf-8") as stream:
        for line in stream:
            row = json.loads(line)
            key = row["mapIndex"], row["roundIndex"]
            grouped.setdefault(key, []).append(row)
    result = []
    for key, rows in sorted(grouped.items()):
        headers = [row for row in rows if row["kind"] == "round"]
        if len(headers) != 1:
            raise ValueError("Expected one spatial round header")
        header = headers[0]
        pressure = {field: header[field] for field in
                    ("tScore", "ctScore", "tStageWins", "ctStageWins", "winTarget",
                     "overtime", "importance")}
        pressure["eitherMapPoint"] = (header["tStageWins"] == header["winTarget"] - 1 or
                                      header["ctStageWins"] == header["winTarget"] - 1)
        route = {}
        for row in rows:
            if (row["kind"] != "player" or not row.get("alive") or
                    row.get("routePlanTick") is None or row.get("directCells") is None or
                    row.get("riskAwareCells") is None or row["directCells"] <= 0):
                continue
            route.setdefault((row["player"], row["routePlanTick"], row["routeKind"],
                              row.get("destinationX"), row.get("destinationY")), row)
        result.append({"mapIndex": key[0], "roundIndex": key[1],
                       "pressureContext": pressure,
                       "postPlantCt": classify_postplant(rows),
                       "cachedPlanDetourMean": (sum(row["riskAwareCells"] / row["directCells"]
                                                    for row in route.values()) / len(route)) if route else None,
                       "cachedPlanDetourSamples": len(route),
                       "openingVictimVisibility": None,
                       "effectiveBombCoverage": None,
                       "exposedStoppingTime": None})
    return result
