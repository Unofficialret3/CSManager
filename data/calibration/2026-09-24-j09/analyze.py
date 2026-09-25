"""Reproduce the predeclared paired J-09 pilot reduction using only stdlib."""
import csv
import json
import math
from pathlib import Path
from statistics import mean, stdev

ROOT = Path(__file__).resolve().parent


def interval(values):
    """Approximate normal interval over independent seed-level differences."""
    if len(values) < 2:
        raise ValueError("At least two complete seed pairs required")
    estimate = mean(values)
    half = 1.96 * stdev(values) / math.sqrt(len(values))
    return {"n": len(values), "difference_pp": 100 * estimate,
            "approx_95_ci_pp": [100 * max(-1, estimate - half), 100 * min(1, estimate + half)]}


def reduce_cohort(name, count, first):
    result = {}
    differences = {}
    for map_name in ["control_01", "Map1"]:
        with (ROOT / name / (map_name + ".csv")).open() as source:
            rows = list(csv.DictReader(source))
        if len(rows) != 2 * count:
            raise ValueError("Incomplete cohort")
        paired = {}
        for row in rows:
            seed = int(row["seed"])
            arm = int(row["composure"])
            if seed not in range(first, first + count) or arm not in (20, 80):
                raise ValueError("Unexpected seed/arm")
            if arm in paired.setdefault(seed, {}):
                raise ValueError("Duplicate seed/arm")
            paired[seed][arm] = row
            if row["aborted"] == "false" and row["winner"] not in ("alpha", "bravo"):
                raise ValueError("Missing completed outcome")
        complete = {seed: pair for seed, pair in paired.items()
                    if len(pair) == 2 and all(r["aborted"] == "false" for r in pair.values())}
        deltas = {seed: int(pair[80]["winner"] == "alpha") - int(pair[20]["winner"] == "alpha")
                  for seed, pair in complete.items()}
        differences[map_name] = deltas
        table = {str(delta): sum(d == delta for d in deltas.values()) for delta in (-1, 0, 1)}
        entry = {"rows": len(rows), "incomplete_pairs": count - len(complete),
                 "paired_win_difference_80_minus_20": interval(list(deltas.values())),
                 "paired_difference_counts": table}
        for arm in (20, 80):
            subset = [r for r in rows if int(r["composure"]) == arm]
            finished = [r for r in subset if r["aborted"] == "false"]
            entry[str(arm)] = {
                "completed": len(finished), "aborted": len(subset) - len(finished),
                "a_wins": sum(r["winner"] == "alpha" for r in finished),
                "a_win_percent": 100 * mean(r["winner"] == "alpha" for r in finished),
                "mean_rounds": mean(int(r["rounds"]) for r in subset),
                "overtime_matches": sum(int(r["ot_rounds"]) > 0 for r in subset),
                "mean_map_point_rounds": mean(int(r["map_point_rounds"]) for r in subset),
                "mean_match_a_pressure": mean(float(r["mean_a_pressure"]) for r in subset),
                "max_a_pressure": max(float(r["max_a_pressure"]) for r in subset),
            }
        result[map_name] = entry
    shared = sorted(set.intersection(*(set(d) for d in differences.values())))
    result["pooled_seed_clusters"] = interval([mean(d[seed] for d in differences.values()) for seed in shared])
    return result


if __name__ == "__main__":
    result = {"validation": reduce_cohort("validation", 4, 909000),
              "held_out": reduce_cohort("held-out", 64, 910000)}
    (ROOT / "results.json").write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(result["held_out"], indent=2))
