"""Audit round-start armored-rifle overlap between J and audited CS2 demos.

This is cohort coverage, not a match verdict: the bundled simulator maps are not
Mirage, and an armored-rifle player count does not match all other equipment.
"""

import argparse
from collections import Counter, defaultdict
import csv
import json
from pathlib import Path

from .calibration_reference import PRIMARY, file_hash
from .j_reference_compare import eligible_round


def simulation_histogram(path, rounds_per_half=12):
    """Count post-buy armored rifle/sniper players in regulation non-pistol rounds."""
    artifact = json.loads(Path(path).read_text())
    if artifact.get("schemaVersion") != 1:
        raise ValueError("Unsupported round-loadout evidence")
    counts = Counter()
    seen = set()
    for snapshot in artifact["rounds"]:
        key = snapshot["mapIndex"], snapshot["roundIndex"]
        if key in seen:
            raise ValueError("Duplicate round-loadout snapshot")
        seen.add(key)
        if not eligible_round(key[1], rounds_per_half):
            continue
        players = snapshot["players"]
        if len(players) != 10 or len({p["player"] for p in players}) != 10:
            raise ValueError("Invalid post-buy player roster")
        counts[sum(p["armor"] > 0 and p["primaryCategory"] in ("RIFLE", "SNIPER")
                   for p in players)] += 1
    return dict(sorted(counts.items()))


def reference_histogram(neutral_root, archive_root):
    """Count exact freeze-end gear in the audited Mirage neutral extracts."""
    counts = Counter()
    missing = demos = 0
    for neutral in sorted(path for path in Path(neutral_root).iterdir() if path.is_dir()):
        source = json.loads((neutral / "source.json").read_text())
        archive = Path(archive_root) / source["demoSha256"]
        manifest = json.loads((archive / "archive.json").read_text())
        if manifest["demoSha256"] != source["demoSha256"]:
            raise ValueError("Archive and neutral source differ")
        ticks_path = archive / "player_ticks.csv"
        if file_hash(ticks_path) != manifest["tables"]["player_ticks.csv"]["sha256"]:
            raise ValueError("Archive player_ticks checksum mismatch")
        with (neutral / "rounds.csv").open(newline="") as stream:
            rounds = {int(row["round_id"].split(":")[-1]): row
                      for row in csv.DictReader(stream)
                      if int(row["round_number"]) not in (1, 13)
                      and int(row["round_number"]) <= 24}
        players = defaultdict(list)
        with (neutral / "players.csv").open(newline="") as stream:
            for player in csv.DictReader(stream):
                tick = int(player["round_id"].split(":")[-1])
                if tick in rounds:
                    players[tick].append(player["player_id"])
        states = defaultdict(dict)
        with ticks_path.open(newline="") as stream:
            for state in csv.DictReader(stream):
                tick = int(state["tick"])
                if tick in rounds:
                    identity = state["steamid"]
                    if identity in states[tick]:
                        raise ValueError("Duplicate freeze-end player state")
                    states[tick][identity] = state
        for tick in rounds:
            roster = players[tick]
            if len(roster) != 10 or len(set(roster)) != 10 or any(
                    identity not in states[tick] or
                    not states[tick][identity]["armor_value"] or
                    not states[tick][identity]["inventory"] for identity in roster):
                missing += 1
                continue
            counts[sum(float(states[tick][identity]["armor_value"]) > 0 and
                       bool(PRIMARY.intersection(json.loads(states[tick][identity]["inventory"])))
                       for identity in roster)] += 1
        demos += 1
    return {"demoCount": demos, "counts": dict(sorted(counts.items())),
            "missingStates": missing}


def main():
    """Print paired coverage histograms without claiming map or cohort parity."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("loadouts", type=Path)
    parser.add_argument("--neutral", type=Path,
                        default=Path("generated/reference/cologne-mirage-v2"))
    parser.add_argument("--archive", type=Path,
                        default=Path("generated/reference/telemetry-v1"))
    args = parser.parse_args()
    print(json.dumps({"simulation": simulation_histogram(args.loadouts),
                      "reference": reference_histogram(args.neutral, args.archive)}, indent=2))


if __name__ == "__main__":
    main()
