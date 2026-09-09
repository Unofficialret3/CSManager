"""Parse a local CS2 demo into neutral facts plus auditable raw event tables.

The public parser groups event types. Same-tick cross-type order is explicitly a
normalization policy, never claimed to be the original network event order.
"""
import argparse
import csv
import hashlib
import importlib.metadata
import json
import math
from pathlib import Path
from .extract_sim import validate

PARSER_VERSION = "0.42.0"
EVENT_NAMES = ["round_start", "round_freeze_end", "round_end", "player_hurt", "player_death",
               "weapon_fire", "bomb_planted", "bomb_defused", "bomb_exploded", "smokegrenade_detonate",
               "flashbang_detonate", "hegrenade_detonate", "inferno_startburn", "player_blind"]
UTILITY = {"hegrenade", "inferno", "molotov", "incgrenade", "smokegrenade", "flashbang", "decoy"}
FIELDS = {
    "rounds": "round_id,source,seed,scenario_hash,map,ticks,duration_s,winner_side,end_reason,bomb_planted,plant_s,defuse_s,eq_value_t,eq_value_ct,buy_type_t,buy_type_ct,round_number",
    "kills": "round_id,tick,t_s,attacker_id,attacker_side,victim_id,victim_side,weapon,headshot,distance,attacker_x,attacker_y,victim_x,victim_y,event_index",
    "damages": "round_id,tick,t_s,attacker_id,victim_id,amount_health,amount_armor,weapon,is_utility,hitgroup,event_index,distance,victim_armored,victim_health_before",
    "players": "round_id,player_id,team,name,side,equipment_value,has_armor,has_helmet",
    "shots": "round_id,tick,t_s,attacker_id,weapon,distance,movement_state,hit,hitgroup,dmg_health,dmg_armor,victim_id,victim_armored",
}


def clean(value):
    """Convert parser null/NaN/scalars into JSON-compatible facts without inventing zeros."""
    if value is None or isinstance(value, float) and not math.isfinite(value):
        return None
    if hasattr(value, "item"):
        return clean(value.item())
    return value


def records(frame):
    """Detach parser dataframes while preserving their within-type row order."""
    return [{k: clean(v) for k, v in r.items()} for r in frame.to_dict("records")]


def identity(value):
    """Steam IDs must stay exact; floating-point identifiers are rejected."""
    if value is None or value == "":
        return ""
    if isinstance(value, float):
        raise ValueError("Parser supplied a floating-point Steam ID")
    return str(value)


def side(value):
    """Decode CS team numbers (2=T, 3=CT); spectators are not players."""
    return {2: "T", 3: "CT", "T": "T", "CT": "CT"}.get(value, "")


def weapon(value):
    """Normalize the optional weapon_ prefix consistently across fire/hurt/death events."""
    return str(value or "").removeprefix("weapon_")


def distance(event):
    """Compute distance from positions in game units, not player_death's distance field."""
    values = [event.get(prefix+axis) for prefix in ("attacker_", "user_") for axis in ("X", "Y", "Z")]
    return math.dist(values[:3], values[3:]) if all(v is not None for v in values) else ""


def normalize(tables, snapshots, source):
    """Normalize complete non-warmup 5v5 rounds and record every exclusion reason.

    Missing roster, incomplete/restarted rounds and knife-only rounds are excluded.
    World events use an empty attacker. Buy classifications and shot hit/miss labels
    remain unknown; raw weapon_fire alone cannot establish an intended target.
    """
    output = {name: [] for name in FIELDS}
    output["source"] = dict(source)
    exclusions = []
    snapshots_by_tick = {}
    for row in snapshots:
        snapshots_by_tick.setdefault(row["tick"], []).append(row)
    ends = tables.get("round_end", [])
    freezes = tables.get("round_freeze_end", [])
    for index, start in enumerate(freezes):
        begin = start["tick"]
        limit = freezes[index+1]["tick"] if index+1 < len(freezes) else math.inf
        rid = "%s:%s" % (source["demoSha256"][:16], begin)
        # Native round_end reports the pre-increment counter; entity-derived round_end
        # reports the incremented counter and string sides. Match by the actual live
        # time window, never by that inconsistent counter.
        reasons = [r for r in ends if begin < r["tick"] < limit]
        if start.get("is_warmup_period") is not False or len(reasons) != 1 or not side(reasons[0].get("winner")):
            exclusions.append(dict(round_id=rid, reason="warmup_or_ambiguous_or_incomplete_round")); continue
        end = reasons[0]
        roster = [r for r in snapshots_by_tick.get(begin, []) if side(r.get("team_num")) and r.get("is_alive") is True]
        if len(roster) != 10 or any(sum(side(p["team_num"]) == s for p in roster) != 5 for s in ("T", "CT")):
            exclusions.append(dict(round_id=rid, reason="missing_complete_live_5v5_roster")); continue
        # Team identity follows the initial roster through halftime. Roster substitutions
        # are intentionally rejected pending an explicit match-team identity adapter.
        if "teamIdentity" not in output["source"]:
            output["source"]["teamIdentity"] = {identity(p["steamid"]): side(p["team_num"]) for p in roster}
        identities = output["source"]["teamIdentity"]
        if any(identity(p["steamid"]) not in identities for p in roster):
            exclusions.append(dict(round_id=rid, reason="roster_substitution")); continue
        selected = {name: [r for r in rows if begin <= r["tick"] <= end["tick"] and r.get("is_warmup_period") is False]
                    for name, rows in tables.items()}
        fires = selected.get("weapon_fire", [])
        if fires and all(weapon(e.get("weapon")).startswith("knife") for e in fires):
            exclusions.append(dict(round_id=rid, reason="knife_only_round")); continue
        pids = {identity(p["steamid"]) for p in roster}
        if any(identity(e.get("user_steamid")) not in pids or identity(e.get("attacker_steamid")) not in pids | {""}
               for kind in ("player_hurt", "player_death") for e in selected.get(kind, [])):
            exclusions.append(dict(round_id=rid, reason="unknown_combatant")); continue
        tick_rate = source["tickRate"]
        elapsed = lambda tick: (tick-begin)/tick_rate
        plant = selected.get("bomb_planted", [])
        defuse = selected.get("bomb_defused", [])
        reason = "BOMB_DEFUSED" if defuse else "BOMB_EXPLODED" if selected.get("bomb_exploded") else {"t_killed":"ELIMINATION", "ct_killed":"ELIMINATION", "time_ran_out":"TIME_EXPIRED"}.get(end.get("reason"), "CS2_REASON_%s" % end.get("reason"))
        equips = {s: [p.get("current_equip_value") for p in roster if side(p["team_num"]) == s] for s in ("T", "CT")}
        output["rounds"].append(dict(round_id=rid,source="demo",map=source["map"],ticks=end["tick"]-begin,
                                     round_number=start["total_rounds_played"]+1 if start.get("total_rounds_played") is not None else "",
                                     duration_s=elapsed(end["tick"]),winner_side=side(end["winner"]),end_reason=reason,
                                     bomb_planted=bool(plant),plant_s=elapsed(plant[0]["tick"]) if plant else "",
                                     defuse_s=elapsed(defuse[0]["tick"]) if defuse else "",
                                     eq_value_t=sum(equips["T"]) if all(v is not None for v in equips["T"]) else "",
                                     eq_value_ct=sum(equips["CT"]) if all(v is not None for v in equips["CT"]) else ""))
        health = {identity(p["steamid"]): p.get("health",100) for p in roster}
        for p in roster:
            pid = identity(p["steamid"])
            output["players"].append(dict(round_id=rid,player_id=pid,team=identities[pid],name=p["name"],side=side(p["team_num"]),
                                          equipment_value=p.get("current_equip_value"),has_armor=p["armor_value"]>0 if p.get("armor_value") is not None else "",
                                          has_helmet=p.get("has_helmet")))
        combined = [(e["tick"], priority, i, kind, e) for priority,kind in enumerate(("player_hurt","player_death"))
                    for i,e in enumerate(selected.get(kind,[]))]
        for ordinal, (_,_,_,kind,e) in enumerate(sorted(combined,key=lambda x:x[:3])):
            a, b = identity(e.get("attacker_steamid")), identity(e["user_steamid"])
            common = dict(round_id=rid,tick=e["tick"]-begin,t_s=elapsed(e["tick"]),attacker_id=a,victim_id=b,weapon=weapon(e.get("weapon")),event_index=ordinal)
            if kind == "player_hurt":
                before = health[b]
                amount = min(float(e["dmg_health"]),before)
                health[b] = max(0,before-amount)
                output["damages"].append(dict(common,amount_health=amount,amount_armor=e.get("dmg_armor"),
                                              is_utility=weapon(e.get("weapon")) in UTILITY,hitgroup=e.get("hitgroup"),distance=distance(e),
                                              victim_armored=(e["armor"]+e.get("dmg_armor",0)>0) if e.get("armor") is not None else "",
                                              victim_health_before=before))
            else:
                output["kills"].append(dict(common,attacker_side=side(e.get("attacker_team_num")),victim_side=side(e["user_team_num"]),
                                            headshot=e.get("headshot"),distance=distance(e),attacker_x=e.get("attacker_X"),attacker_y=e.get("attacker_Y"),
                                            victim_x=e.get("user_X"),victim_y=e.get("user_Y")))
                health[b] = 0
        for e in fires:
            pid = identity(e.get("user_steamid"))
            if pid in pids:
                output["shots"].append(dict(round_id=rid,tick=e["tick"]-begin,t_s=elapsed(e["tick"]),attacker_id=pid,weapon=weapon(e.get("weapon"))))
    output["source"]["excludedRounds"] = exclusions
    output["source"]["rounds"] = len(output["rounds"])
    output["source"]["eventOrderPolicy"] = "tick; damage-before-death; original parser order within each type (not network order)"
    output["source"]["unavailable"] = ["shot_target_assignment", "shot_hit_probability", "movement_classification", "buy_classification", "zone_paths"]
    # Validate through the same textual boundary as a file export.
    normalized = {table: [{k: cell(row.get(k)) for k in columns.split(",")} for row in output[table]] for table,columns in FIELDS.items()}
    normalized["source"] = output["source"]
    validate(normalized)
    return normalized


def cell(value):
    """Use blank for unavailable facts and lowercase booleans in neutral CSV."""
    if value is None: return ""
    if isinstance(value,bool): return str(value).lower()
    return str(value)


def write_export(data, tables, directory):
    """Write a fresh neutral export, retaining the raw observations for audit."""
    directory = Path(directory)
    directory.mkdir(parents=True)
    for table, columns in FIELDS.items():
        with (directory/(table+".csv")).open("w",encoding="utf-8",newline="") as file:
            writer=csv.DictWriter(file,fieldnames=columns.split(","),lineterminator="\n")
            writer.writeheader();writer.writerows(data[table])
    (directory/"source.json").write_text(json.dumps(data["source"],indent=2,allow_nan=False)+"\n",encoding="utf-8")
    (directory/"raw-events.json").write_text(json.dumps(tables,ensure_ascii=False,allow_nan=False)+"\n",encoding="utf-8")
    return data


def extract(demo, directory, metadata):
    """Parse a demo once for events, once for freeze snapshots; write a new output directory."""
    from demoparser2 import DemoParser
    if importlib.metadata.version("demoparser2") != PARSER_VERSION:
        raise ValueError("Use demoparser2=="+PARSER_VERSION)
    demo, directory = Path(demo), Path(directory)
    if directory.exists():
        raise ValueError("Output directory already exists; choose a new directory")
    digest = hashlib.sha256()
    with demo.open("rb") as file:
        for block in iter(lambda: file.read(1024*1024), b""): digest.update(block)
    sha = digest.hexdigest()
    parser = DemoParser(str(demo))
    header = parser.parse_header()
    if header.get("map_name") != metadata["map"]:
        raise ValueError("Demo map does not match the declared dataset")
    available = set(parser.list_game_events())
    # round_end/start can be synthesized from entity state and absent from list_game_events.
    required = {"round_freeze_end","player_hurt","player_death","weapon_fire"}
    if not required.issubset(available):
        raise ValueError("Demo lacks required events: "+str(sorted(required-available)))
    parsed = parser.parse_events([n for n in EVENT_NAMES if n in available or n in ("round_start", "round_end")],
                                 player=["team_num","X","Y","Z","armor_value","health","velocity_X","velocity_Y"],
                                 other=["total_rounds_played","is_warmup_period"])
    tables = {name:records(frame) for name,frame in parsed}
    snapshots = records(parser.parse_ticks(["team_num","armor_value","has_helmet","current_equip_value","is_alive","health"],
                                           ticks=[r["tick"] for r in tables["round_freeze_end"]]))
    source = dict(metadata,schemaVersion=1,source="demo",demoSha256=sha,demoFile=demo.name,
                  parser={"tool":"demoparser2","version":PARSER_VERSION},header=header,
                  gameBuild=header.get("patch_version","unknown"))
    data = normalize(tables,snapshots,source)
    # Retain every parsed selected event, including warmup and excluded rounds, for audit
    # and future metrics. No second download on another patch is necessary.
    return write_export(data, tables, directory)


def main():
    """Require explicit dataset provenance; parser test files cannot masquerade as pro data."""
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("demo");parser.add_argument("--out",required=True)
    parser.add_argument("--from-archive",action="store_true",help="Read an archive directory instead of reparsing a .dem")
    parser.add_argument("--map",default="de_mirage");parser.add_argument("--event",required=True)
    parser.add_argument("--match-url",required=True);parser.add_argument("--played-at",required=True)
    parser.add_argument("--sample-kind",choices=["professional","parser-test"],required=True)
    parser.add_argument("--tick-rate",type=float,default=64)
    args=parser.parse_args()
    if not math.isfinite(args.tick_rate) or args.tick_rate<=0: parser.error("Invalid tick rate")
    source=dict(map=args.map,event=args.event,matchUrl=args.match_url,playedAt=args.played_at,sampleKind=args.sample_kind,tickRate=args.tick_rate)
    if args.from_archive:
        from .archive_reader import extract_archive
        data=extract_archive(args.demo,args.out,source)
    else:
        data=extract(args.demo,args.out,source)
    print("Exported %d complete rounds; excluded %d. %s"%(len(data["rounds"]),len(data["source"]["excludedRounds"]),args.out))


if __name__ == "__main__":
    main()
