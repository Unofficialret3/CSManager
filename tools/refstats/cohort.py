"""Audit complete match maps across demo parts and summarize regulation/OT separately.

A filename suffix never establishes overtime. The exported game round counter does.
Overlapping or missing rounds fail closed; files are never silently concatenated.
"""
import argparse
from collections import Counter
import copy
import json
from pathlib import Path
from .extract_sim import load, validate
from .metrics import compute

TABLES = ("rounds", "players", "kills", "damages", "shots")


def merge_match(parts, match, regulation_rounds=24):
    """Join ordered parts using round counters and persistent Steam IDs, verifying the score.

    Reject gaps, overlaps, different rosters, missing anchors and wrong final scores.
    Returns neutral facts with real team names plus a compact audit summary.
    """
    if not parts or regulation_rounds < 1:
        raise ValueError("Missing parts or invalid regulation length")
    merged = {name: [] for name in TABLES}
    merged["source"] = dict(parts[0]["source"])
    first = parts[0]
    roster = [p for p in first["players"] if p["round_id"] == first["rounds"][0]["round_id"]]
    team_names = {}
    for team, anchor in match["teamAnchors"].items():
        found = [p for p in roster if p["name"] == anchor]
        if len(found) != 1 or found[0]["team"] in team_names:
            raise ValueError("Missing/ambiguous roster anchor: " + anchor)
        team_names[found[0]["team"]] = team
    if len(team_names) != 2:
        raise ValueError("Two distinct team anchors required")
    identities = {p["player_id"]: team_names[p["team"]] for p in roster}
    numbers = []
    hashes = set()
    for part in parts:
        s = part["source"]
        if s["demoSha256"] in hashes:
            raise ValueError("Duplicate demo content")
        hashes.add(s["demoSha256"])
        if any(s.get(k) != first["source"].get(k) for k in ("map", "gameBuild", "event", "matchUrl", "playedAt", "parser")):
            raise ValueError("Part provenance differs")
        if s.get("excludedRounds"):
            raise ValueError("Excluded rounds require review before joining")
        for row in part["rounds"]:
            numbers.append(int(row["round_number"]))
        for name in TABLES:
            merged[name].extend(copy.deepcopy(part[name]))
    if numbers != list(range(1, len(numbers)+1)):
        raise ValueError("Round gap, overlap or out-of-order parts")
    for p in merged["players"]:
        if p["player_id"] not in identities:
            raise ValueError("Roster substitution between parts")
        p["team"] = identities[p["player_id"]]
    merged["source"]["rounds"] = len(numbers)
    validate(merged)
    metrics = compute(merged)
    score = {t["team"]: t["wins"] for t in metrics["teams"]}
    if score != match["expectedScore"]:
        raise ValueError("Reconstructed score %r differs from expected %r" % (score, match["expectedScore"]))
    summary = dict(matchId=match["matchId"], matchUrl=match["matchUrl"], score=score,
                   parts=len(parts), rounds=len(numbers), regulationRounds=min(regulation_rounds,len(numbers)),
                   overtimeRounds=max(0,len(numbers)-regulation_rounds),
                   sideWins=dict(Counter(r["winner_side"] for r in merged["rounds"])),
                   duration=metrics["duration"], teams=metrics["teams"])
    return merged, summary


def subset(data, overtime, regulation_rounds):
    """Select whole rounds by the game counter, preserving neutral event relationships."""
    ids = {r["round_id"] for r in data["rounds"] if (int(r["round_number"]) > regulation_rounds) == overtime}
    result = {name: [r for r in data[name] if r["round_id"] in ids] for name in TABLES}
    result["source"] = dict(data["source"], rounds=len(ids))
    return result


def summarize(manifest, directory):
    """Validate all manifest exports, join maps, and report round-weighted descriptive metrics."""
    matches = manifest["matches"]
    if len({m["matchId"] for m in matches}) != len(matches):
        raise ValueError("Duplicate match ID")
    known = {m["matchId"] for m in matches}
    if any(d["matchId"] not in known for d in manifest["demos"]):
        raise ValueError("Unknown match ID")
    all_data = {name: [] for name in TABLES}
    all_data["source"] = {"schemaVersion": 1, "source": "demo"}
    summaries, inputs = [], []
    seen_hashes = set()
    regulation = manifest["regulationRounds"]
    for match in matches:
        entries = [d for d in manifest["demos"] if d["matchId"] == match["matchId"]]
        if [d["part"] for d in entries] != list(range(1,len(entries)+1)):
            raise ValueError("Missing or unordered part")
        parts = []
        for entry in entries:
            data = load(Path(directory)/entry["sha256"])
            s = data["source"]
            if entry["sha256"] in seen_hashes:
                raise ValueError("Duplicate demo content across cohort")
            seen_hashes.add(entry["sha256"])
            expected = dict(demoSha256=entry["sha256"], demoFile=entry["demoFile"],
                            playedAt=entry["playedAt"], matchUrl=match["matchUrl"],
                            map=manifest["map"], gameBuild=manifest["gameBuild"],
                            event=manifest["event"], parser=manifest["parser"],
                            source="demo", sampleKind="professional")
            if any(s.get(k) != v for k,v in expected.items()) or entry["matchUrl"] != match["matchUrl"]:
                raise ValueError("Export provenance disagrees with manifest")
            numbers = [int(r["round_number"]) for r in data["rounds"]]
            if len(numbers) != entry["rounds"] or numbers[0] != entry["firstRound"] or numbers[-1] != entry["lastRound"]:
                raise ValueError("Part round range disagrees with manifest")
            parts.append(data)
            inputs.append(dict(entry, excludedRounds=s["excludedRounds"]))
        merged, summary = merge_match(parts,match,regulation)
        summaries.append(summary)
        for name in TABLES:
            all_data[name].extend(merged[name])
    # A cohort can contain more than two teams; player IDs must still name one team.
    affiliations = {}
    for p in all_data["players"]:
        if p["player_id"] in affiliations and affiliations[p["player_id"]] != p["team"]:
            raise ValueError("Player changed team inside cohort")
        affiliations[p["player_id"]] = p["team"]
    reports = {}
    for label,data in (("all",all_data),("regulation",subset(all_data,False,regulation)),("overtime",subset(all_data,True,regulation))):
        if not data["rounds"]:
            reports[label] = None
            continue
        computed = compute(data)
        reports[label] = dict(rounds=len(data["rounds"]),
                              sideWins=dict(Counter(r["winner_side"] for r in data["rounds"])),
                              duration=computed["duration"], teams=computed["teams"], players=computed["players"])
    return dict(map=manifest["map"],gameBuild=manifest["gameBuild"],maps=len(matches),files=len(inputs),
                weighting="round-weighted; descriptive only; no clustered confidence intervals",
                matches=summaries,inputs=inputs,metrics=reports)



def build_snapshot(manifest, directory, output, version, extracted_at):
    """Build targets only after multipart audit; preserve its full replay manifest and summary."""
    from .targets import build
    summary = summarize(manifest, directory)
    directories = [Path(directory)/d["sha256"] for d in manifest["demos"]]
    build(directories, output, version, extracted_at)
    manifest = dict(manifest, targetsVersion=version)
    for name,value in (("manifest.json",manifest),("summary.json",summary)):
        (Path(output)/name).write_text(json.dumps(value,indent=2,allow_nan=False)+"\n",encoding="utf-8")
    return summary


def main():
    """Audit existing local exports and write a new small, reproducible cohort report."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest");parser.add_argument("directory")
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--out");mode.add_argument("--snapshot-out")
    parser.add_argument("--version",type=int);parser.add_argument("--extracted-at")
    args = parser.parse_args()
    manifest = json.loads(Path(args.manifest).read_text())
    if args.snapshot_out:
        if args.version is None or args.extracted_at is None:
            parser.error("Snapshot requires --version and --extracted-at")
        build_snapshot(manifest,args.directory,args.snapshot_out,args.version,args.extracted_at)
        return
    result = summarize(manifest,args.directory)
    with Path(args.out).open("x",encoding="utf-8") as file:
        file.write(json.dumps(result,indent=2,allow_nan=False)+"\n")


if __name__ == "__main__":
    main()
