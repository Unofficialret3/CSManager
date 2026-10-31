"""Run and report a predeclared Gate 4 active-pool control campaign."""
import argparse
from concurrent.futures import ProcessPoolExecutor
import json
import os
from pathlib import Path
import random
import subprocess
import sys

from .gate4_match_metrics import aggregate_series, measure_series
from .gate4_spatial_metrics import measure_spatial
from .run_match_acceptance import ROOT, sha256, frozen_content


def validate_manifest(manifest):
    """Reject overlapping seeds and invalid map/format cells before observing output."""
    if manifest.get("schemaVersion") != 1 or manifest.get("pool") != "data/match-pools/active-v1.json":
        raise ValueError("Unsupported control manifest or pool")
    arms = manifest.get("arms")
    if not isinstance(arms, list) or not arms:
        raise ValueError("Control arms are required")
    names, ranges = set(), []
    for arm in arms:
        name, count, seed = arm["name"], arm["count"], arm["firstSeed"]
        if name in names:
            raise ValueError("Duplicate control arm")
        names.add(name)
        if not name or any(c not in "abcdefghijklmnopqrstuvwxyz0123456789-_" for c in name):
            raise ValueError("Invalid arm name")
        if not isinstance(count, int) or not 1 <= count <= 1000 or not isinstance(seed, int):
            raise ValueError("Invalid arm count or seed")
        if seed < -(2**63) or seed + count - 1 > 2**63 - 1:
            raise ValueError("Seed range exceeds signed 64-bit range")
        best_of, forced = arm["bestOf"], arm["forceMap"]
        if best_of not in (1, 3):
            raise ValueError("Control format must be BO1 or BO3")
        if best_of == 1 and forced not in {f"Map{i}" for i in range(1, 8)}:
            raise ValueError("Invalid forced map")
        if best_of == 3 and forced:
            raise ValueError("BO3 must use unforced veto")
        ranges.append((seed, seed + count - 1, name))
    ranges.sort()
    for previous, following in zip(ranges, ranges[1:]):
        if previous[1] >= following[0]:
            raise ValueError("Overlapping control seed ranges")
    return arms


def required_series(root, manifest):
    """List every declared series only when all arm directories are complete."""
    result = {}
    for arm in validate_manifest(manifest):
        cohort = Path(root) / arm["name"] / "cohort"
        series = [cohort / f"series-{index:04d}" for index in range(1, arm["count"] + 1)]
        for path in series:
            if not path.is_dir() or not (path / "events.jsonl.gz").is_file():
                raise FileNotFoundError(f"Missing declared control series: {path}")
        actual = sorted(path.name for path in cohort.glob("series-*") if path.is_dir())
        if actual != [path.name for path in series]:
            raise ValueError(f"Unexpected series directories in {cohort}")
        result[arm["name"]] = series
    return result


def same_frozen_inputs(manifests):
    """Require byte-identical jars, JSON inputs and source across every arm."""
    if not manifests:
        raise ValueError("No frozen arm manifests")
    keys = ("jars", "contentSha256", "sourceSha256")
    first = {key: manifests[0][key] for key in keys}
    if any({key: manifest[key] for key in keys} != first for manifest in manifests[1:]):
        raise ValueError("Control arms used different frozen inputs")


def summarize_pressure(round_pairs):
    """Count exact public J-09 score-pressure contexts without inferred stakes."""
    labels = ("regulation-other", "regulation-map-point", "overtime-other",
              "overtime-map-point")
    cells = {label: dict(rounds=0, ctWins=0, plants=0, defuses=0,
                         importanceSum=0.0, importanceMean=None) for label in labels}
    for fact, observed in round_pairs:
        pressure = observed["pressureContext"]
        if fact["isOvertime"] != pressure["overtime"]:
            raise ValueError("Overtime mismatch between event and spatial contexts")
        if not 0 <= pressure["importance"] <= .8:
            raise ValueError("Invalid pressure importance")
        label = ("overtime" if pressure["overtime"] else "regulation") + "-" + (
            "map-point" if pressure["eitherMapPoint"] else "other")
        cell = cells[label]
        cell["rounds"] += 1
        cell["ctWins"] += fact["ctWin"]
        cell["plants"] += fact["plantEligible"]
        cell["defuses"] += fact["defused"]
        cell["importanceSum"] += pressure["importance"]
    for cell in cells.values():
        if cell["rounds"]:
            cell["importanceMean"] = cell["importanceSum"] / cell["rounds"]
    return cells


def summarize_retakes(round_pairs):
    """Separate full post-plant proximity from early movement and CT deaths."""
    summary = dict(explodedWithTwoCtAtPlant=0, explodedNoCtWithinSixCells=0,
                   explodedEarlyNoApproachLateWithinSix=0,
                   explodedNoSixAllPlantCtDead=0, explodedNoSixCtStillAlive=0)
    for fact, observed in round_pairs:
        postplant = observed["postPlantCt"]
        if fact["outcomeReason"] != "BOMB_EXPLODED" or postplant["classification"] == "ineligible":
            continue
        summary["explodedWithTwoCtAtPlant"] += 1
        within = postplant["anyCtWithinSixCellsPostPlant"]
        if postplant["classification"] == "no_approach" and within:
            summary["explodedEarlyNoApproachLateWithinSix"] += 1
        if within:
            continue
        summary["explodedNoCtWithinSixCells"] += 1
        summary["explodedNoSixAllPlantCtDead"] += int(postplant["allCtAtPlantDeadByLastTick"])
        summary["explodedNoSixCtStillAlive"] += int(postplant["ctAliveAtLastObservedTick"] > 0)
    return summary


def retake_rate_interval(series_totals, bootstrap_samples=2000, bootstrap_seed=20260929):
    """Estimate the no-six-cell explosion rate with complete series as units."""
    if not series_totals or bootstrap_samples < 0:
        raise ValueError("Need series totals and nonnegative bootstrap count")
    numerator = sum(row["explodedNoCtWithinSixCells"] for row in series_totals)
    denominator = sum(row["explodedWithTwoCtAtPlant"] for row in series_totals)
    values = []
    rng = random.Random(bootstrap_seed)
    for _ in range(bootstrap_samples):
        sampled = [series_totals[rng.randrange(len(series_totals))] for _ in series_totals]
        sample_denominator = sum(row["explodedWithTwoCtAtPlant"] for row in sampled)
        if sample_denominator:
            values.append(sum(row["explodedNoCtWithinSixCells"] for row in sampled) /
                          sample_denominator)
    values.sort()
    return {"seriesUnits": len(series_totals), "bootstrapSamples": bootstrap_samples,
            "numerator": numerator, "denominator": denominator,
            "value": numerator / denominator if denominator else None,
            "ci95": [values[int(.025 * (len(values) - 1))],
                     values[int(.975 * (len(values) - 1))]] if len(series_totals) > 1 and values else None}


def plan_detour_interval(series_pairs, bootstrap_samples=2000, bootstrap_seed=20260930):
    """Resample complete series for the distinct cached-plan detour ratio."""
    totals = [(sum(row["cachedPlanDetourMean"] * row["cachedPlanDetourSamples"]
                   for _, row in series if row["cachedPlanDetourSamples"]),
               sum(row["cachedPlanDetourSamples"] for _, row in series)) for series in series_pairs]
    if not totals or bootstrap_samples < 0:
        raise ValueError("Need series totals and nonnegative bootstrap count")
    numerator = sum(n for n, _ in totals)
    denominator = sum(d for _, d in totals)
    rng = random.Random(bootstrap_seed)
    values = []
    for _ in range(bootstrap_samples):
        sampled = [totals[rng.randrange(len(totals))] for _ in totals]
        sample_denominator = sum(d for _, d in sampled)
        if sample_denominator:
            values.append(sum(n for n, _ in sampled) / sample_denominator)
    values.sort()
    return {"seriesUnits": len(totals), "bootstrapSamples": bootstrap_samples,
            "numerator": numerator, "denominator": denominator,
            "value": numerator / denominator if denominator else None,
            "ci95": [values[int(.025 * (len(values) - 1))],
                     values[int(.975 * (len(values) - 1))]] if len(totals) > 1 and values else None}


def summarize_spatial(series_pairs):
    """Reduce all rounds and each played map with complete-series uncertainty."""
    if not series_pairs:
        raise ValueError("Need at least one spatial series")
    maps = sorted({observed["mapIndex"] for series in series_pairs for _, observed in series})
    grouped = {"all": series_pairs}
    for map_index in maps:
        selected = [[pair for pair in series if pair[1]["mapIndex"] == map_index]
                    for series in series_pairs]
        grouped[f"map-{map_index}"] = [series for series in selected if series]
    result = {}
    for name, units in grouped.items():
        pairs = [pair for series in units for pair in series]
        rows = [observed for _, observed in pairs]
        classifications = {}
        for row in rows:
            label = row["postPlantCt"]["classification"]
            classifications[label] = classifications.get(label, 0) + 1
        detour_samples = sum(row["cachedPlanDetourSamples"] for row in rows)
        detour_total = sum(row["cachedPlanDetourMean"] * row["cachedPlanDetourSamples"]
                           for row in rows if row["cachedPlanDetourSamples"])
        result[name] = {"rounds": len(rows), "seriesUnits": len(units),
                        "postPlantClassifications": classifications,
                        **summarize_retakes(pairs),
                        "explodedNoSixRate": retake_rate_interval(
                            [summarize_retakes(series) for series in units]),
                        "cachedPlanDetourSamples": detour_samples,
                        "cachedPlanDetourMean": detour_total / detour_samples if detour_samples else None,
                        "cachedPlanDetour": plan_detour_interval(units)}
    return result


def capture_spatial_arm(root, arm, pool):
    """Resume one arm's read-only sidecars, rejecting hash or content drift."""
    destination = Path(root) / arm["name"]
    frozen = json.loads((destination / "manifest.json").read_text(encoding="utf-8"))
    if frozen["contentSha256"] != frozen_content(ROOT):
        raise ValueError("Repository content changed after arm freeze")
    signatures = json.loads((destination / "cohort" / "signatures.json").read_text(encoding="utf-8"))
    if len(signatures) != arm["count"]:
        raise ValueError("Missing acceptance signatures")
    spatial = destination / "spatial"
    spatial.mkdir(exist_ok=True)
    ledger = destination / "spatial-signatures.jsonl"
    records = [json.loads(line) for line in ledger.read_text(encoding="utf-8").splitlines()] if ledger.exists() else []
    if len(records) > arm["count"]:
        raise ValueError("Spatial ledger exceeds declared count")
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
    for index, signature in enumerate(signatures):
        seed = arm["firstSeed"] + index
        if signature["seed"] != seed or signature["aborted"]:
            raise ValueError("Acceptance signature seed or abort mismatch")
        output = spatial / f"series-{index + 1:04d}.jsonl.gz"
        if index < len(records):
            if (records[index]["seed"] != seed or records[index]["eventHash"] != signature["eventHash"]
                    or not output.is_file() or records[index]["sidecarSha256"] != sha256(output)):
                raise ValueError("Recorded spatial sidecar mismatch")
            continue
        if output.exists():
            raise FileExistsError(f"Unrecorded spatial sidecar: {output}")
        command = [java, "-Xmx768m", "-cp", str(destination / "lib" / "*"),
                   "io.github.unofficialret3.cssim.batch.Gate4SpatialCapture", str(output), str(seed),
                   str(ROOT / pool), str(arm["bestOf"])]
        if arm["forceMap"]:
            command.append(arm["forceMap"])
        completed = subprocess.run(command, cwd=ROOT, capture_output=True, text=True, check=True)
        event_hash = completed.stdout.strip()
        if event_hash != signature["eventHash"]:
            raise ValueError(f"Spatial observation changed event hash at seed {seed}")
        record = {"seed": seed, "eventHash": event_hash, "sidecarSha256": sha256(output)}
        with ledger.open("a", encoding="utf-8") as stream:
            stream.write(json.dumps(record, sort_keys=True) + "\n")
        records.append(record)
    if frozen["contentSha256"] != frozen_content(ROOT):
        raise ValueError("Repository content changed during spatial capture")
    return records


def report(root, manifest):
    """Verify every event stream and build complete-arm whole-series estimates."""
    paths = required_series(root, manifest)
    frozen = [json.loads((Path(root) / arm["name"] / "manifest.json").read_text(encoding="utf-8"))
              for arm in validate_manifest(manifest)]
    same_frozen_inputs(frozen)
    output = {"schemaVersion": 1, "controlManifestSha256": sha256(Path(root) / "CONTROL.json"),
              "analysisSourceSha256": {path.relative_to(ROOT).as_posix(): sha256(path) for path in
                                       (ROOT / "tools/refstats/gate4_control.py",
                                        ROOT / "tools/refstats/gate4_match_metrics.py",
                                        ROOT / "tools/refstats/gate4_spatial_metrics.py",
                                        ROOT / "tools/refstats/full_match.py")},
              "arms": {}}
    # Every worker consumes a complete, independent series. Executor.map retains
    # manifest order, so worker scheduling cannot change any grouped estimate.
    with ProcessPoolExecutor(max_workers=min(8, os.cpu_count() or 1)) as workers:
        for name, series in paths.items():
            measured = list(workers.map(measure_series, series))
            arm_root = Path(root) / name
            spatial_records = [json.loads(line) for line in
                               (arm_root / "spatial-signatures.jsonl").read_text(encoding="utf-8").splitlines()]
            signatures = json.loads((arm_root / "cohort" / "signatures.json").read_text(encoding="utf-8"))
            if len(spatial_records) != len(series) or len(signatures) != len(series):
                raise FileNotFoundError(f"Missing spatial records or signatures for {name}")
            sidecars = []
            for index, signature in enumerate(signatures):
                sidecar = arm_root / "spatial" / f"series-{index + 1:04d}.jsonl.gz"
                record = spatial_records[index]
                if (measured[index]["eventHash"] != signature["eventHash"] or
                        record["seed"] != signature["seed"] or record["eventHash"] != signature["eventHash"]
                        or not sidecar.is_file() or record["sidecarSha256"] != sha256(sidecar)):
                    raise ValueError(f"Spatial sidecar mismatch in {name}, series {index + 1}")
                sidecars.append(sidecar)
            pressure_pairs = []
            spatial_series_pairs = []
            for index, observed in enumerate(workers.map(measure_spatial, sidecars)):
                facts = {(row["mapIndex"], row["roundIndex"]): row for row in measured[index]["rounds"]}
                if {(row["mapIndex"], row["roundIndex"]) for row in observed} != set(facts):
                    raise ValueError(f"Spatial rounds differ from verified events in {name}, series {index + 1}")
                series_pairs = []
                for row in observed:
                    fact = facts[row["mapIndex"], row["roundIndex"]]
                    series_pairs.append((fact, row))
                pressure_pairs.extend(series_pairs)
                spatial_series_pairs.append(series_pairs)
            spatial_summary = summarize_spatial(spatial_series_pairs)
            output["arms"][name] = {"series": len(series),
                                    "signaturesSha256": sha256(Path(root) / name / "cohort" / "signatures.json"),
                                    "metrics": aggregate_series(measured),
                                    "pressureCells": summarize_pressure(pressure_pairs),
                                    "spatial": spatial_summary["all"],
                                    "spatialByMap": {key: value for key, value in spatial_summary.items()
                                                     if key != "all"}}
    return output


def main():
    """Run one declared arm or report the complete immutable control cohort."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("out", type=Path)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--arm")
    group.add_argument("--spatial-arm")
    group.add_argument("--report", action="store_true")
    args = parser.parse_args()
    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    arms = validate_manifest(manifest)
    args.out.mkdir(parents=True, exist_ok=True)
    frozen = args.out / "CONTROL.json"
    if frozen.exists():
        if frozen.read_bytes() != args.manifest.read_bytes():
            raise ValueError("Control manifest changed after campaign began")
    else:
        frozen.write_bytes(args.manifest.read_bytes())
    if args.report:
        result = report(args.out, manifest)
        destination = args.out / "control-report.json"
        if destination.exists():
            raise FileExistsError(destination)
        destination.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(destination)
        return
    if args.spatial_arm:
        arm = next((item for item in arms if item["name"] == args.spatial_arm), None)
        if arm is None:
            parser.error("Unknown declared arm")
        print(len(capture_spatial_arm(args.out, arm, manifest["pool"])))
        return
    arm = next((item for item in arms if item["name"] == args.arm), None)
    if arm is None:
        parser.error("Unknown declared arm")
    destination = args.out / arm["name"]
    subprocess.run([sys.executable, "-m", "tools.refstats.run_match_acceptance", str(destination),
                    "--count", str(arm["count"]), "--seed", str(arm["firstSeed"]),
                    "--pool", manifest["pool"], "--best-of", str(arm["bestOf"]),
                    *(["--force-map", arm["forceMap"]] if arm["forceMap"] else [])],
                   cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
