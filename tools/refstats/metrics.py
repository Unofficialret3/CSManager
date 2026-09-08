"""One raw-event reduction for simulated and real rounds; no parser dependency."""
import argparse
import json
import math
from collections import defaultdict
from .extract_sim import boolean, load, number, validate

ASSIST_DAMAGE = 20.0
TRADE_SECONDS = 5.0


def ratio(a, b):
    """Undefined denominators produce None (JSON null), never a fabricated zero."""
    return a / b if b else None


def wilson(wins, n):
    """Return the two-sided 95% Wilson bounds for a positive binomial count."""
    if n <= 0 or not 0 <= wins <= n:
        raise ValueError("Invalid binomial counts")
    z = 1.959963984540054
    p, z2 = wins/n, z*z
    center = (p+z2/(2*n))/(1+z2/n)
    half = z*math.sqrt(p*(1-p)/n+z2/(4*n*n))/(1+z2/n)
    return max(0, center-half), min(1, center+half)


def reduce_round(row, roster, events, trade_seconds=TRADE_SECONDS):
    """Derive facts from event order, including damage before kills and causal trades."""
    stats = {pid: dict(player_id=pid, team=p["team"], name=p["name"], side=p["side"],
                      kills=0, deaths=0, assists=0, damage=0.0, gun_damage=0.0,
                      opening_kills=0, opening_deaths=0, traded=False) for pid, p in roster.items()}
    damage = defaultdict(float)
    history = []
    for _, kind, event in sorted(events, key=lambda item: item[0]):
        a, b = event["attacker_id"], event["victim_id"]
        enemy = a in roster and roster[a]["team"] != roster[b]["team"]
        if kind == "damages":
            if enemy:
                amount = number(event["amount_health"])
                damage[a, b] += amount
                stats[a]["damage"] += amount
                if not boolean(event["is_utility"]):
                    stats[a]["gun_damage"] += amount
        else:
            stats[b]["deaths"] += 1
            if not enemy:  # Real world/team kills are deaths, not credited enemy frags/openings.
                continue
            stats[a]["kills"] += 1
            for helper in roster:
                if helper != a and roster[helper]["team"] == roster[a]["team"] and damage[helper, b] >= ASSIST_DAMAGE:
                    stats[helper]["assists"] += 1
            if not history:
                stats[a]["opening_kills"] = 1
                stats[b]["opening_deaths"] = 1
            for previous in history:
                delay = number(event["t_s"]) - number(previous["t_s"])
                dead = previous["victim_id"]
                if previous["attacker_id"] == b and roster[dead]["team"] == roster[a]["team"] and 0 <= delay <= trade_seconds+1e-9:
                    stats[dead]["traded"] = True
            history.append(event)
    for p in stats.values():
        p["survived"] = p["deaths"] == 0
        p["kast"] = bool(p["kills"] or p["assists"] or p["survived"] or p["traded"])
    return dict(round_id=row["round_id"], winner_side=row["winner_side"], end_reason=row["end_reason"],
                duration_s=number(row["duration_s"]), planted=boolean(row["bomb_planted"]),
                opening_time=number(history[0]["t_s"]) if history else None,
                players=list(stats.values()))


def compute(data, trade_seconds=TRADE_SECONDS):
    """Calculate round/player/team summaries from either neutral source with identical rules."""
    validate(data)
    rosters, events = defaultdict(dict), defaultdict(list)
    for p in data["players"]:
        rosters[p["round_id"]][p["player_id"]] = p
    for kind in ("kills", "damages"):
        for e in data[kind]:
            events[e["round_id"]].append((int(e["event_index"]), kind, e))
    rounds = [reduce_round(r, rosters[r["round_id"]], events[r["round_id"]], trade_seconds) for r in data["rounds"]]
    appearances = defaultdict(list)
    for r in rounds:
        for p in r["players"]:
            appearances[p["player_id"]].append(p)
    players = []
    for pid, rows in appearances.items():
        n = len(rows)
        first = rows[0]
        totals = {key: sum(p[key] for p in rows) for key in ("kills", "deaths", "assists", "damage", "gun_damage", "kast", "opening_kills", "opening_deaths")}
        players.append(dict(player_id=pid, player_name=first["name"], team=first["team"], rounds=n,
                            kills_per_round=totals["kills"]/n, deaths_per_round=totals["deaths"]/n,
                            assists_per_round=totals["assists"]/n, adr=totals["damage"]/n, adr_gun=totals["gun_damage"]/n,
                            kast=totals["kast"]/n, opening_attempt_rate=(totals["opening_kills"]+totals["opening_deaths"])/n,
                            opening_win_rate=ratio(totals["opening_kills"],totals["opening_kills"]+totals["opening_deaths"])))
    teams = []
    for team in dict.fromkeys(p["team"] for p in data["players"]):
        selected = [(r, [p for p in r["players"] if p["team"] == team]) for r in rounds]
        selected = [(r, ps) for r, ps in selected if ps]
        n = len(selected)
        wins = sum(r["winner_side"] == ps[0]["side"] for r, ps in selected)
        opening = sum(any(p["opening_kills"] or p["opening_deaths"] for p in ps) for _, ps in selected)
        opening_wins = sum(p["opening_kills"] for _, ps in selected for p in ps)
        low, high = wilson(wins,n)
        player_n = sum(len(ps) for _, ps in selected)
        teams.append(dict(team=team, rounds=n, wins=wins, win_rate=wins/n, ci95_low=low, ci95_high=high,
                          kills_per_round=sum(p["kills"] for _, ps in selected for p in ps)/n,
                          adr_per_player_round=sum(p["damage"] for _, ps in selected for p in ps)/player_n,
                          kast=sum(p["kast"] for _, ps in selected for p in ps)/player_n,
                          opening_rate=opening/n, opening_win_rate=ratio(opening_wins,opening),
                          plant_rate=sum(r["planted"] and ps[0]["side"] == "T" for r, ps in selected)/n))
    seconds = sorted(r["duration_s"] for r in rounds)
    n = len(seconds)
    duration = dict(mean_seconds=sum(seconds)/n, min_seconds=seconds[0], p50_seconds=seconds[math.ceil(n*.5)-1],
                    p90_seconds=seconds[math.ceil(n*.9)-1], max_seconds=seconds[-1])
    return dict(rounds=rounds, players=players, teams=teams, duration=duration)


def main():
    """Reduce one neutral export to deterministic JSON; undefined values remain null."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory")
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    from pathlib import Path
    Path(args.out).write_text(json.dumps(compute(load(args.directory)), indent=2, allow_nan=False)+"\n",encoding="utf-8")


if __name__ == "__main__":
    main()
