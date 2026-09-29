"""Exploratory flash distance/facing bins from extracted demo telemetry.

This does not reconstruct map LOS or identify the flash that caused a duration rise.
It is an observational coverage probe, not a fitted effect curve.
"""

from __future__ import annotations

import csv
import math
from collections import Counter, defaultdict
from pathlib import Path


ROOT = Path("generated/reference/telemetry-v1")
DISTANCE_EDGES = (500, 1000, 1600)
ANGLE_EDGES = (45, 90, 135)


def rows(path: Path):
    with path.open(newline="") as stream:
        yield from csv.DictReader(stream)


def bin_index(value: float, edges: tuple[int, ...]) -> int:
    return sum(value >= edge for edge in edges)


def analyze(root: Path = ROOT) -> Counter:
    """Count candidate victims by detonation distance, view angle and duration rise."""
    counts: Counter = Counter()
    for demo in sorted(path for path in root.iterdir() if path.is_dir()):
        flashes = []
        for event in rows(demo / "events" / "flashbang_detonate.csv"):
            if event["is_freeze_period"] == "True" or event["is_warmup_period"] == "True":
                continue
            flashes.append((int(event["tick"]), float(event["x"]), float(event["y"]), float(event["z"])))
        if not flashes:
            continue
        needed = set()
        for tick, *_ in flashes:
            needed.add(tick - 1)
            needed.update(range(tick + 1, tick + 5))
        frames = defaultdict(dict)
        for frame in rows(demo / "player_ticks.csv"):
            tick = int(frame["tick"])
            if tick in needed and frame["steamid"]:
                frames[tick][frame["steamid"]] = frame
        for tick, gx, gy, gz in flashes:
            before = frames[tick - 1]
            for steamid, frame in before.items():
                if frame["is_alive"] != "True" or not all(frame[field] for field in ("X", "Y", "Z", "yaw", "flash_duration")):
                    continue
                x, y, z = (float(frame[field]) for field in ("X", "Y", "Z"))
                distance = math.dist((x, y, z), (gx, gy, gz))
                bearing = math.degrees(math.atan2(gy - y, gx - x))
                angle = abs((bearing - float(frame["yaw"]) + 180) % 360 - 180)
                baseline = float(frame["flash_duration"])
                later = [float(frames[tick + dt][steamid]["flash_duration"])
                         for dt in range(1, 5)
                         if steamid in frames[tick + dt] and frames[tick + dt][steamid]["flash_duration"]]
                if not later:
                    continue
                key = (bin_index(distance, DISTANCE_EDGES), bin_index(angle, ANGLE_EDGES))
                counts[key[0], key[1], "eligible"] += 1
                if max(later) > baseline + 0.2:
                    counts[key[0], key[1], "rise"] += 1
    return counts


if __name__ == "__main__":
    counts = analyze()
    print("distance_bin angle_bin eligible flash_duration_rise")
    for distance in range(4):
        for angle in range(4):
            print(distance, angle, counts[distance, angle, "eligible"], counts[distance, angle, "rise"])
    print("TOTAL", sum(value for key, value in counts.items() if key[-1] == "eligible"),
          sum(value for key, value in counts.items() if key[-1] == "rise"))
