"""Read-only Gate 4 CT action-zone timing reduction."""
import argparse
import gzip
import hashlib
import json
import math
import random
from pathlib import Path

from .gate4_match_metrics import measure_series
from .run_match_acceptance import frozen_content


def reduce_round(header, rows, planted_site, outcome):
    """Reduce one planted round without treating a dead CT's position as approach."""
    cell_size = header["cellSize"]
    if cell_size <= 0 or not planted_site:
        raise ValueError("Positive cell size and planted site are required")
    ct = [row for row in rows if row["kind"] == "player" and row["side"] == "CT"
          and row["bombX"] is not None and row["bombY"] is not None]
    if not ct:
        raise ValueError("Planted round has no CT spatial samples")
    if any("actionZone" not in row for row in ct):
        raise ValueError("Diagnostic sidecar lacks actionZone")
    plant_tick = min(row["tick"] for row in ct)
    initial = [row for row in ct if row["tick"] == plant_tick and row["alive"]]
    initial_ids = {row["player"] for row in initial}
    planted_bomb = ct[0]["bombX"], ct[0]["bombY"]
    distance = lambda row: math.hypot(row["x"] / cell_size - planted_bomb[0],
                                      row["y"] / cell_size - planted_bomb[1])
    living = [row for row in ct if row["alive"] and row["player"] in initial_ids]
    site_holds = [row["tick"] - plant_tick for row in living
                  if row["action"] == "Hold" and row.get("actionZone") == planted_site]
    return {"ctAtPlant": len(initial),
            "allInitialCtHoldOtherZone": bool(initial) and all(
                row["action"] == "Hold" and row.get("actionZone") != planted_site
                for row in initial),
            "siteHoldFirstTenSeconds": any(tick < 100 for tick in site_holds),
            "siteHoldEver": bool(site_holds),
            "firstSiteHoldDelayTicks": min(site_holds) if site_holds else None,
            "minimumCtDistanceAtPlant": min((distance(row) for row in initial), default=None),
            "noSixExplosion": (outcome == "BOMB_EXPLODED" and len(initial) >= 2
                               and min((distance(row) for row in living), default=math.inf) > 6)}


def planted_sites(events):
    """Return the planted site by complete round key."""
    sites = {}
    current = None
    for event in events:
        kind, data = event["type"], event["data"]
        if kind == "RoundLifecycle" and data["kind"] == "STARTED":
            if current is not None:
                raise ValueError("Nested round")
            context = data["context"]
            current = context["mapIndex"], context["roundIndex"]
        elif kind == "RoundLifecycle" and data["kind"] == "COMPLETED":
            if current is None:
                raise ValueError("Unpaired round completion")
            current = None
        elif kind == "BombPlanted":
            if current is None or current in sites:
                raise ValueError("Plant outside round or duplicate plant")
            sites[current] = data["site"]["value"]
    if current is not None:
        raise ValueError("Incomplete round")
    return sites


def reduce_spatial_rounds(rows, sites, outcomes):
    """Join spatial round observations to independently verified outcomes."""
    result = []
    header = None
    players = []
    seen = set()

    def finish():
        if header is None:
            return
        key = header["mapIndex"], header["roundIndex"]
        if key in seen:
            raise ValueError("Duplicate spatial round")
        seen.add(key)
        if key in sites:
            if key not in outcomes:
                raise ValueError("Missing independently verified outcome")
            result.append({"mapIndex": key[0], "roundIndex": key[1],
                           "outcomeReason": outcomes[key],
                           **reduce_round(header, players, sites[key], outcomes[key])})

    for row in rows:
        if row["kind"] == "round":
            finish()
            header = row
            players = []
        elif row["kind"] == "player":
            if header is None:
                raise ValueError("Spatial player before round header")
            players.append(row)
    finish()
    if seen != set(outcomes) or not set(sites).issubset(seen):
        raise ValueError("Spatial and verified event rounds differ")
    return result


def summarize_series(series_rows, bootstrap_samples=2000, bootstrap_seed=20260930):
    """Summarize action-zone rates with complete series as bootstrap units."""
    if not series_rows or bootstrap_samples < 0 or len({row["series"] for row in series_rows}) != len(series_rows):
        raise ValueError("Need distinct complete series and nonnegative bootstrap count")
    measures = ("noSixRate", "allOffsiteAtPlantRate", "siteHoldTenRate",
                "siteHoldTenGivenNoSix", "siteHoldTenGivenDefuse")
    totals = []
    for series in series_rows:
        counts = {name: [0, 0] for name in measures}
        for row in series["rounds"]:
            if row["ctAtPlant"] < 2:
                continue
            exploded = row["outcomeReason"] == "BOMB_EXPLODED"
            defused = row["outcomeReason"] == "BOMB_DEFUSED"
            no_six = row["noSixExplosion"]
            site_hold = row["siteHoldFirstTenSeconds"]
            counts["noSixRate"][0] += int(no_six)
            counts["noSixRate"][1] += int(exploded)
            counts["allOffsiteAtPlantRate"][0] += int(row["allInitialCtHoldOtherZone"])
            counts["allOffsiteAtPlantRate"][1] += 1
            counts["siteHoldTenRate"][0] += int(site_hold)
            counts["siteHoldTenRate"][1] += 1
            counts["siteHoldTenGivenNoSix"][0] += int(site_hold and no_six)
            counts["siteHoldTenGivenNoSix"][1] += int(no_six)
            counts["siteHoldTenGivenDefuse"][0] += int(site_hold and defused)
            counts["siteHoldTenGivenDefuse"][1] += int(defused)
        totals.append(counts)

    output = {"unit": "complete series", "seriesUnits": len(series_rows),
              "bootstrapSamples": bootstrap_samples}
    rng = random.Random(bootstrap_seed)
    for name in measures:
        numerator = sum(row[name][0] for row in totals)
        denominator = sum(row[name][1] for row in totals)
        estimates = []
        for _ in range(bootstrap_samples):
            selected = [totals[rng.randrange(len(totals))][name] for _ in totals]
            sampled_denominator = sum(item[1] for item in selected)
            if sampled_denominator:
                estimates.append(sum(item[0] for item in selected) / sampled_denominator)
        estimates.sort()
        ci = ([estimates[int(0.025 * (len(estimates) - 1))],
               estimates[int(0.975 * (len(estimates) - 1))]] if estimates else None)
        output[name] = {"numerator": numerator, "denominator": denominator,
                        "value": numerator / denominator if denominator else None,
                        "ci95": ci}
    return output


def sha256(path):
    """Hash a complete evidence file without loading it into memory."""
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def report(control_root, diagnostic_root):
    """Reverify every declared Map4/Map6 diagnostic series against frozen events."""
    control_root, diagnostic_root = Path(control_root), Path(diagnostic_root)
    control_manifest = json.loads((control_root / "CONTROL.json").read_text(encoding="utf-8"))
    diagnostic_manifest = json.loads((diagnostic_root / "manifest.json").read_text(encoding="utf-8"))
    if diagnostic_manifest["controlManifestSha256"] != sha256(control_root / "CONTROL.json"):
        raise ValueError("Diagnostic and frozen control manifests differ")
    arms = diagnostic_manifest["arms"]
    if {arm["name"] for arm in arms} != {"map4-bo1", "map6-bo1"} or any(
            arm not in control_manifest["arms"] for arm in arms):
        raise ValueError("Diagnostic arms differ from frozen control")
    output = {"schemaVersion": 1,
              "controlManifestSha256": diagnostic_manifest["controlManifestSha256"],
              "diagnosticManifestSha256": sha256(diagnostic_root / "manifest.json"),
              "analysisSourceSha256": sha256(Path(__file__)), "arms": {}}
    for arm in arms:
        name = arm["name"]
        frozen_arm = json.loads((control_root / name / "manifest.json").read_text(encoding="utf-8"))
        if frozen_arm["contentSha256"] != frozen_content(Path(__file__).resolve().parents[2]):
            raise ValueError(f"Repository JSON content changed since frozen control: {name}")
        signatures = json.loads((control_root / name / "cohort/signatures.json").read_text(encoding="utf-8"))
        ledger_path = diagnostic_root / name / "signatures.jsonl"
        ledger = [json.loads(line) for line in ledger_path.read_text(encoding="utf-8").splitlines()]
        if len(signatures) != arm["count"] or len(ledger) != arm["count"]:
            raise ValueError(f"Incomplete diagnostic arm: {name}")
        series_rows = []
        for index, (signature, record) in enumerate(zip(signatures, ledger), 1):
            sidecar = diagnostic_root / name / f"series-{index:04d}.jsonl.gz"
            if (record["series"] != index or record["seed"] != signature["seed"] or
                    record["eventHash"] != signature["eventHash"] or
                    record["sidecarSha256"] != sha256(sidecar)):
                raise ValueError(f"Diagnostic signature mismatch: {name} series {index}")
            event_dir = control_root / name / "cohort" / f"series-{index:04d}"
            measured = measure_series(event_dir)
            if measured["eventHash"] != signature["eventHash"]:
                raise ValueError(f"Frozen event mismatch: {name} series {index}")
            with gzip.open(event_dir / "events.jsonl.gz", "rt", encoding="utf-8") as stream:
                next(stream)
                sites = planted_sites(map(json.loads, stream))
            outcomes = {(row["mapIndex"], row["roundIndex"]): row["outcomeReason"]
                        for row in measured["rounds"]}
            with gzip.open(sidecar, "rt", encoding="utf-8") as stream:
                rounds = reduce_spatial_rounds(map(json.loads, stream), sites, outcomes)
            series_rows.append({"series": f"series-{index:04d}", "rounds": rounds})
        output["arms"][name] = summarize_series(series_rows)
    return output


def main():
    """Build a content-addressed complete-arm diagnostic report."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("control_root", type=Path)
    parser.add_argument("diagnostic_root", type=Path)
    args = parser.parse_args()
    result = report(args.control_root, args.diagnostic_root)
    destination = args.diagnostic_root / "action-zone-report.json"
    if destination.exists():
        raise FileExistsError(destination)
    destination.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(destination)


if __name__ == "__main__":
    main()
