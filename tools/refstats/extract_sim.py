"""Read and validate neutral CSV events without consuming Java's derived reports."""
import csv
import json
import math
from pathlib import Path

REQUIRED = {
    "rounds": {"round_id", "source", "duration_s", "winner_side", "bomb_planted", "end_reason"},
    "players": {"round_id", "player_id", "team", "name", "side"},
    "kills": {"round_id", "event_index", "tick", "t_s", "attacker_id", "victim_id", "weapon"},
    "damages": {"round_id", "event_index", "tick", "t_s", "attacker_id", "victim_id", "amount_health", "is_utility"},
    "shots": {"round_id", "tick", "t_s", "attacker_id", "weapon"},
}


def number(value):
    """Return a finite numeric observation; reject missing or nonfinite values."""
    value = float(value)
    if not math.isfinite(value):
        raise ValueError("Nonfinite numeric observation")
    return value


def boolean(value):
    """Decode an explicit boolean; missing observations must not become false."""
    if value not in ("true", "false"):
        raise ValueError("Expected explicit true/false, got %r" % value)
    return value == "true"


def read_rows(path):
    """Read UTF-8 quoted CSV, including multiline names and empty values."""
    with Path(path).open(encoding="utf-8", newline="") as file:
        reader = csv.DictReader(file, strict=True)
        rows = list(reader)
        if any(None in row or any(v is None for v in row.values()) for row in rows):
            raise ValueError("Malformed CSV row in %s" % path)
        return reader.fieldnames or [], rows


def load(directory):
    """Load a complete export and reject missing tables, bad IDs or ambiguous ordering."""
    directory = Path(directory)
    source = json.loads((directory / "source.json").read_text(encoding="utf-8"))
    if source.get("schemaVersion") != 1 or source.get("source") not in ("sim", "demo"):
        raise ValueError("Unsupported source/schema")
    data = {"source": source}
    for table, required in REQUIRED.items():
        columns, rows = read_rows(directory / (table + ".csv"))
        if not required.issubset(columns):
            raise ValueError("Missing %s columns: %s" % (table, sorted(required-set(columns))))
        data[table] = rows
    validate(data)
    if source.get("rounds") != len(data["rounds"]):
        raise ValueError("Source round count disagrees with tables (incomplete export)")
    return data


def validate(data):
    """Validate the facts required by the shared reducer before calculating any metric."""
    rounds = {}
    for row in data["rounds"]:
        rid = row["round_id"]
        if rid in rounds or number(row["duration_s"]) < 0 or row["winner_side"] not in ("T", "CT"):
            raise ValueError("Invalid/duplicate round %s" % rid)
        boolean(row["bomb_planted"])
        rounds[rid] = row
    if not rounds:
        raise ValueError("No complete rounds")
    rosters = {rid: {} for rid in rounds}
    for row in data["players"]:
        rid, pid = row["round_id"], row["player_id"]
        if rid not in rosters or pid in rosters[rid] or not pid or not row["team"] or row["side"] not in ("T", "CT"):
            raise ValueError("Invalid player-round")
        rosters[rid][pid] = row
    for roster in rosters.values():
        if len(roster) != 10 or any(sum(p["side"] == side for p in roster.values()) != 5 for side in ("T", "CT")):
            raise ValueError("Expected a complete 5v5 roster")
        for side in ("T", "CT"):
            if len({p["team"] for p in roster.values() if p["side"] == side}) != 1:
                raise ValueError("One team must occupy each side")
        if len({p["team"] for p in roster.values()}) != 2:
            raise ValueError("Expected two distinct teams")
    order = {rid: {} for rid in rounds}
    for table in ("kills", "damages"):
        for event in data[table]:
            rid = event["round_id"]
            if rid not in rounds or (event["victim_id"] not in rosters[rid] or event["attacker_id"] not in rosters[rid] and event["attacker_id"] != ""):
                raise ValueError("Unknown event round/player")
            ordinal = int(event["event_index"])
            time = number(event["t_s"])
            if ordinal < 0 or ordinal in order[rid] or time < 0 or time > number(rounds[rid]["duration_s"]) + 1e-8:
                raise ValueError("Invalid event order/time")
            order[rid][ordinal] = time
            if table == "damages":
                if number(event["amount_health"]) < 0:
                    raise ValueError("Negative damage")
                boolean(event["is_utility"])
    for sequence in order.values():
        times = [t for _, t in sorted(sequence.items())]
        if times != sorted(times):
            raise ValueError("Event ordinal contradicts time")
