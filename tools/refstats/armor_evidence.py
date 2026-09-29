"""Summarize observed CS2 hit and armor telemetry without fitting game rules.

Run from the repository root: python3 -m tools.refstats.armor_evidence
The 40 archived demo directories are input; this script never reparses or edits them.
"""

import argparse
import csv
import hashlib
import json
import math
from collections import Counter, defaultdict
from pathlib import Path
from statistics import median

FIREARMS = frozenset({"ak47", "aug", "awp", "cz75a", "deagle", "elite", "famas",
                      "fiveseven", "galilar", "glock", "hkp2000", "m4a1", "mac10",
                      "mp7", "mp9", "p250", "ssg08", "tec9", "xm1014"})


def digest(path):
    """Hash an archived table to reject changed or incomplete source data."""
    value = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            value.update(block)
    return value.hexdigest()


def load_hits(root):
    """Yield accepted enemy firearm hits with a distinct before/after armor state."""
    directories = sorted(root.glob("*/archive.json"))
    if not directories:
        raise ValueError("No archive manifests under " + str(root))
    for manifest_path in directories:
        manifest = json.loads(manifest_path.read_text())
        table = manifest_path.parent / "events/player_hurt.csv"
        if digest(table) != manifest["tables"]["events/player_hurt.csv"]["sha256"]:
            raise ValueError("Archived player_hurt hash mismatch: " + str(table))
        with table.open(newline="") as source:
            for row in csv.DictReader(source):
                if row["is_warmup_period"] != "False" or row["is_freeze_period"] != "False":
                    continue
                if not row["attacker_steamid"] or row["attacker_steamid"] == row["user_steamid"]:
                    continue
                if int(float(row["attacker_team_num"])) == int(row["user_team_num"]):
                    continue
                if row["weapon"] not in FIREARMS:
                    continue
                try:
                    before_armor = int(row["user_armor_value"])
                    after_armor = int(row["armor"])
                    before_health = int(row["user_health"])
                    after_health = int(row["health"])
                    armor_damage = int(row["dmg_armor"])
                    health_damage = int(row["dmg_health"])
                except (ValueError, TypeError):
                    continue
                yield dict(demo=manifest["demoFile"], demo_sha256=manifest["demoSha256"],
                           row=int(row["parser_row"]), tick=int(row["tick"]),
                           round=int(row["total_rounds_played"]), victim=row["user_steamid"],
                           weapon=row["weapon"], hitgroup=row["hitgroup"],
                           armor_before=before_armor, armor_after=after_armor,
                           armor_damage=armor_damage, health_before=before_health,
                           health_after=after_health, health_damage=health_damage,
                           distance=math.dist([float(row["attacker_" + axis]) for axis in ("X", "Y", "Z")],
                                              [float(row["user_" + axis]) for axis in ("X", "Y", "Z")]))


def report(root):
    """Produce a compact, deterministic report with explicit observation filters."""
    hits = list(load_hits(root))
    # Same victim and tick can contain multiple impacts with ambiguous event order.
    multiplicity = Counter((h["demo_sha256"], h["tick"], h["victim"]) for h in hits)
    isolated = [h for h in hits if multiplicity[h["demo_sha256"], h["tick"], h["victim"]] == 1]
    # dmg_health is an integer event field; game health may differ by one from it.
    consistent = [h for h in isolated if h["armor_before"] - h["armor_after"] == h["armor_damage"]
                  and abs(h["health_before"] - h["health_after"]
                          - min(h["health_damage"], h["health_before"])) <= 1]
    eligible = [h for h in consistent if h["health_after"] > 0]
    groups = defaultdict(Counter)
    for h in eligible:
        band = "armored" if h["armor_before"] > 0 else "unarmored"
        groups[h["hitgroup"]][band] += 1
        groups[h["hitgroup"]]["armor_loss" if h["armor_damage"] > 0 else "no_armor_loss"] += 1
    examples = []
    for hitgroup in ("head", "chest", "stomach", "left_arm", "right_arm", "left_leg", "right_leg"):
        candidates = [h for h in eligible if h["hitgroup"] == hitgroup and h["armor_before"] > 0]
        if candidates:
            examples.append(min(candidates, key=lambda h: (h["demo"], h["tick"], h["row"])))
    catalog = {w["id"]: w for w in json.loads(Path("data/weapons.json").read_text())["weapons"]}
    aliases = {"ak47": "ak_47", "glock": "glock_18", "hkp2000": "p2000"}
    comparison = {}
    for observed, catalog_id in aliases.items():
        weapon = catalog[catalog_id]
        rows = [h for h in eligible if h["weapon"] == observed and h["hitgroup"] == "chest"
                and h["armor_before"] >= 90 and h["distance"] <= 250]
        controls = [h for h in eligible if h["weapon"] == observed and h["hitgroup"] == "chest"
                    and h["armor_before"] == 0 and h["distance"] <= 250]
        health_errors = []
        armor_errors = []
        for h in rows:
            raw = weapon["baseDamage"] * weapon["rangeModifier"] ** (h["distance"] / 500.0)
            retained = raw * weapon["armorPenetration"]
            spent = math.ceil((raw - retained) * 0.5)
            health_errors.append(abs(h["health_damage"] - retained))
            armor_errors.append(abs(h["armor_damage"] - spent))
        comparison[observed] = dict(n=len(rows), mean_absolute_health_error=round(sum(health_errors) / len(rows), 3) if rows else None,
                                    mean_absolute_armor_error=round(sum(armor_errors) / len(rows), 3) if rows else None,
                                    armor_within_one=sum(error <= 1 for error in armor_errors),
                                    median_health=median(h["health_damage"] for h in rows) if rows else None,
                                    median_armor=median(h["armor_damage"] for h in rows) if rows else None,
                                    unarmored_n=len(controls),
                                    unarmored_median_health=median(h["health_damage"] for h in controls) if controls else None)
    return dict(archives=len(list(root.glob("*/archive.json"))), raw_hits=len(hits),
                isolated=len(isolated), consistent=len(consistent), nonfatal=len(eligible),
                by_hitgroup={k: dict(v) for k, v in sorted(groups.items())},
                close_range_chest_model=comparison, examples=examples)


def main():
    """Print JSON evidence suitable for independent review."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", type=Path, default=Path("generated/reference/telemetry-v1"))
    arguments = parser.parse_args()
    print(json.dumps(report(arguments.archive), indent=2, sort_keys=True))


if __name__ == "__main__":
    main()
