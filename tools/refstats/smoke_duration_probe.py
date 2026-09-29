"""Measure CS2 smoke detonation-to-expiry lifetimes from hashed demo archives.

The event interval includes bloom and dissipation; it is not an observed visual or
line-of-sight blocking duration.
"""

import argparse
from collections import Counter
import csv
import hashlib
import json
from pathlib import Path


EVENTS = ("smokegrenade_detonate", "smokegrenade_expired")


def event_rows(demo, name, manifest):
    """Read a CSV only after matching its archived SHA-256 digest."""
    relative = "events/" + name + ".csv"
    path = demo / relative
    expected = manifest["tables"][relative]["sha256"]
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError("Archive checksum mismatch: " + str(path))
    with path.open(newline="") as stream:
        return [((row["entityid"], row["x"], row["y"], row["z"]), int(row["tick"]))
                for row in csv.DictReader(stream)]


def analyze(root):
    """Pair each entity's ordered detonation and expiry, retaining exclusions."""
    durations = Counter()
    missing_start = missing_end = demo_count = 0
    tick_rate = None
    for demo in sorted(path for path in Path(root).iterdir() if path.is_dir()):
        manifest = json.loads((demo / "archive.json").read_text())
        rate = manifest["options"]["tickRate"]
        if tick_rate is not None and rate != tick_rate:
            raise ValueError("Mixed demo tick rates")
        tick_rate = rate
        starts = event_rows(demo, EVENTS[0], manifest)
        ends = event_rows(demo, EVENTS[1], manifest)
        timeline = sorted([(tick, 1, identity) for identity, tick in starts] +
                          [(tick, 0, identity) for identity, tick in ends])
        open_starts = {}
        for tick, kind, identity in timeline:
            if kind == 1:
                if identity in open_starts:
                    raise ValueError("Ambiguous smoke location and entity in " + str(demo))
                open_starts[identity] = tick
            elif identity in open_starts:
                durations[tick - open_starts.pop(identity)] += 1
            else:
                missing_start += 1
        missing_end += len(open_starts)
        demo_count += 1
    return {"demoCount": demo_count, "tickRate": tick_rate,
            "matchedTicks": dict(sorted(durations.items())),
            "unmatchedDetonations": missing_end, "unmatchedExpiries": missing_start}


def main():
    """Print the reproducible archive-wide smoke-lifetime census."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", type=Path, nargs="?", default=Path("generated/reference/telemetry-v1"))
    args = parser.parse_args()
    print(json.dumps(analyze(args.root), indent=2))


if __name__ == "__main__":
    main()
