"""Independent J-series event reducer and acceptance reconciliation (schema 1).

Reads raw emitted records, never Java metric values as calculation inputs. Fire kills
count in K/D; fire damage is separate, excluded from assists, ADR and rating. Trades
use firearm kills only, per the existing versioned project definition.
"""
import argparse
import gzip
import hashlib
import json
import math
from collections import Counter, defaultdict
from pathlib import Path

KNOWN_EVENTS = {"CombatActivity", "Tick", "Kill", "RoundEnded", "Damage", "BombPlanted",
                "UtilityThrown", "UtilityActive", "PlayerBlinded", "FireDamage", "FireKill",
                "TacticEvent", "RoundLifecycle", "EconomyAdjusted"}
ASSIST_DAMAGE = 20.0
TRADE_TICKS = 50


def player(value):
    """Unwrap a typed player identity from the neutral record schema."""
    return value["value"]


def reduce_round(context, events, roster):
    """Reduce a completed round; roster identities persist through side swaps."""
    outcome = [e["data"]["outcome"] for e in events if e["type"] == "RoundEnded"]
    if len(outcome) != 1:
        raise ValueError("Completed round must have exactly one outcome")
    outcome = outcome[0]
    damage = defaultdict(float)
    counters = {p: Counter() for p in roster}
    dead, clutch = set(), {}
    firearm_kills = []
    for event in events:
        kind, data = event["type"], event["data"]
        if kind not in {"Damage", "FireDamage", "Kill", "FireKill"}:
            continue
        attacker = player(data["attacker" if kind == "Damage" else
                               "killer" if kind == "Kill" else "thrower"])
        victim = player(data["victim"])
        if attacker not in roster or victim not in roster:
            raise ValueError("Unknown player")
        friendly = roster[attacker] == roster[victim]
        if kind in {"Damage", "FireDamage"}:
            amount = data["amount"]
            if not math.isfinite(amount) or amount < 0:
                raise ValueError("Invalid damage")
            key = ("friendly" if friendly else "enemy") + ("FirearmDamage" if kind == "Damage" else "FireDamage")
            counters[attacker][key] += amount
            if kind == "Damage" and not friendly:
                damage[attacker, victim] += amount
            continue
        if victim in dead:
            raise ValueError("Duplicate death")
        counters[attacker]["teamKills" if friendly else "enemyKills"] += 1
        if kind == "Kill":
            firearm_kills.append((data["tickIndex"], attacker, victim))
            if not friendly:
                for helper in roster:
                    if helper != attacker and roster[helper] == roster[attacker] and damage[helper, victim] >= ASSIST_DAMAGE:
                        counters[helper]["assists"] += 1
        dead.add(victim)
        survivors = [p for p in roster if roster[p] == roster[victim] and p not in dead]
        opponents = sum(p not in dead and roster[p] != roster[victim] for p in roster)
        if len(survivors) == 1 and opponents:
            clutch.setdefault(survivors[0], opponents)
    traded = {victim for i, (tick, killer, victim) in enumerate(firearm_kills)
              if any(target == killer and roster[avenger] == roster[victim] and 0 <= later - tick <= TRADE_TICKS
                     for later, avenger, target in firearm_kills[i + 1:])}
    winner_team = context["sides"]["terrorists" if outcome["winner"] == "T" else "counterTerrorists"]["value"]
    fields = ("enemyKills", "teamKills", "assists", "enemyFirearmDamage", "friendlyFirearmDamage",
              "enemyFireDamage", "friendlyFireDamage")
    rows = [dict(id={"value": p}, team={"value": roster[p]},
                 **{key: counters[p][key] for key in fields}, survived=p not in dead,
                 tradedDeath=p in traded, clutchOpponents=clutch.get(p),
                 clutchWon=p in clutch and roster[p] == winner_team) for p in roster]
    return {"context": context, "outcome": outcome, "players": rows}


def aggregate(rounds, rating):
    """Aggregate numerators before evaluating the published project rating."""
    players = {}
    for round_ in rounds:
        for row in round_["players"]:
            p = player(row["id"])
            if p not in players:
                players[p] = dict(id=row["id"], team=row["team"], roundsPlayed=0, enemyKills=0,
                                  teamKills=0, deaths=0, assists=0, enemyFirearmDamage=0.0,
                                  survivedRounds=0, tradedDeaths=0, multiKillHistogram=Counter(),
                                  clutchAttempts=0, clutchWins=0)
            total = players[p]
            for key in ("enemyKills", "teamKills", "assists", "enemyFirearmDamage"):
                total[key] += row[key]
            total["roundsPlayed"] += 1
            total["deaths"] += not row["survived"]
            total["survivedRounds"] += row["survived"]
            total["tradedDeaths"] += row["tradedDeath"]
            total["clutchAttempts"] += row["clutchOpponents"] is not None
            total["clutchWins"] += row["clutchWon"]
            total["multiKillHistogram"][str(row["enemyKills"])] += 1
    for total in players.values():
        n = total["roundsPlayed"]
        total["rating"] = sum(rating[weight] * (total[field] / n / rating[reference]) for weight, field, reference in (
            ("killWeight", "enemyKills", "killReference"),
            ("damageWeight", "enemyFirearmDamage", "damageReference"),
            ("survivalWeight", "survivedRounds", "survivalReference")))
    return list(players.values())


def reduce_events(header, events):
    """Consume complete ordered events and independently reconcile signed cash changes."""
    roster = {r["player"]: r["team"] for r in header["roster"]}
    if len(roster) != len(header["roster"]) or len(set(roster.values())) != 2:
        raise ValueError("Invalid roster")
    rounds, economy, current, context = [], {}, [], None
    diagnostics = dict(roundLengths=[], sideWins=Counter(), outcomes=Counter(), purchases=0,
                       purchaseSpend=0, utilityThrows=0, plants=0, overtimeRounds=0,
                       negativeResets=0, cappedAwards=0)
    last_tick = -1
    for event in events:
        kind, data = event["type"], event["data"]
        if kind not in KNOWN_EVENTS:
            raise ValueError("Unknown event type: " + kind)
        tick = data["tickIndex"]
        if tick < last_tick:
            raise ValueError("Events not in emission-time order")
        last_tick = tick
        if kind == "EconomyAdjusted":
            entry = data["entry"]
            p = player(entry["player"])
            if p not in roster or entry["team"]["value"] != roster[p]:
                raise ValueError("Ledger identity mismatch")
            if p not in economy:
                if entry["reason"] != "RESET":
                    raise ValueError("Ledger does not start with RESET")
                economy[p] = dict(id={"value": p}, team=entry["team"], totalSpend=0, totalAwards=0, endBalance=0)
            account = economy[p]
            delta = entry["appliedDelta"]
            if account["endBalance"] + delta != entry["balance"] or entry["balance"] < 0:
                raise ValueError("Ledger arithmetic mismatch")
            account["endBalance"] = entry["balance"]
            if entry["reason"] == "PURCHASE":
                if delta > 0:
                    raise ValueError("Purchase credits money")
                account["totalSpend"] -= delta
                diagnostics["purchases"] += 1
                diagnostics["purchaseSpend"] -= delta
            elif delta > 0:
                account["totalAwards"] += delta
            diagnostics["negativeResets"] += entry["reason"] == "RESET" and delta < 0
            diagnostics["cappedAwards"] += entry["nominalDelta"] > max(0, delta)
        if kind == "UtilityThrown":
            diagnostics["utilityThrows"] += 1
        if kind == "BombPlanted":
            diagnostics["plants"] += 1
        if kind == "RoundLifecycle":
            boundary = data["kind"]
            if boundary == "STARTED":
                if context is not None:
                    raise ValueError("Nested round")
                context, current = data["context"], []
            elif boundary == "COMPLETED":
                if context is None or data["context"] != context:
                    raise ValueError("Unpaired round completion")
                reduced = reduce_round(context, current, roster)
                rounds.append(reduced)
                diagnostics["roundLengths"].append((tick - context["startTick"]) / 10)
                diagnostics["sideWins"][reduced["outcome"]["winner"]] += 1
                diagnostics["outcomes"][reduced["outcome"]["reason"]] += 1
                diagnostics["overtimeRounds"] += context["roundIndex"] >= 2 * header["format"]["regulationRoundsPerHalf"]
                context = None
            elif boundary != "ABORTED":
                raise ValueError("Unknown boundary")
        elif context is not None:
            current.append(event)
    if context is not None and not header["aborted"]:
        raise ValueError("Incomplete round in completed series")
    for account in header["balances"]:
        if economy[account["player"]]["endBalance"] != account["balance"]:
            raise ValueError("Final engine balance mismatch")
    if set(economy) != {a["player"] for a in header["balances"]}:
        raise ValueError("Final account set mismatch")
    # Independently recover map winners and series score from round outcomes.
    maps = {}
    for row in rounds:
        m = row["context"]["mapIndex"]
        side = row["outcome"]["winner"]
        winner = row["context"]["sides"]["terrorists" if side == "T" else "counterTerrorists"]["value"]
        maps.setdefault(m, []).append(winner)
    if not header["aborted"]:
        winners = []
        half = header["format"]["regulationRoundsPerHalf"]
        ot = header["format"]["overtimeRoundsPerHalf"]
        for outcomes in maps.values():
            decisive = outcomes if len(outcomes) <= half * 2 else outcomes[half * 2 + ((len(outcomes)-half*2-1)//(ot*2))*(ot*2):]
            counts = Counter(decisive)
            winner, wins = counts.most_common(1)[0]
            if wins != (half + 1 if len(outcomes) <= half * 2 else ot + 1):
                raise ValueError("Map did not finish at the required score")
            winners.append(winner)
        if winners != [t["value"] for t in header["mapWinners"]]:
            raise ValueError("Map winner reconciliation failed")
        score = Counter(winners)
        if {t: score[t] for t in set(roster.values())} != header["seriesScore"]["wins"]:
            raise ValueError("Series score reconciliation failed")
        if not winners or score[header["winner"]] != header["format"]["bestOf"] // 2 + 1:
            raise ValueError("Series winner reconciliation failed")
    return dict(rounds=rounds, players=aggregate(rounds, header["rating"]), economy=list(economy.values())), diagnostics


def compare(expected, actual, path="root"):
    """Compare every field; floating sums allow only arithmetic rounding, never metric drift."""
    if isinstance(expected, dict):
        if not isinstance(actual, dict) or expected.keys() != actual.keys():
            raise AssertionError(f"{path}: keys differ")
        for key in expected:
            compare(expected[key], actual[key], f"{path}.{key}")
    elif isinstance(expected, list):
        if not isinstance(actual, list) or len(expected) != len(actual):
            raise AssertionError(f"{path}: list lengths differ")
        for i, (left, right) in enumerate(zip(expected, actual)):
            compare(left, right, f"{path}[{i}]")
    elif isinstance(expected, float):
        if not isinstance(actual, (int, float)) or not math.isclose(expected, actual, rel_tol=1e-12, abs_tol=1e-9):
            raise AssertionError(f"{path}: {expected} != {actual}")
    elif expected != actual:
        raise AssertionError(f"{path}: {expected!r} != {actual!r}")


def verify(directory, include_rounds=False):
    """Verify one series; optionally return its independently reduced round facts."""
    directory = Path(directory)
    digest = hashlib.sha256()
    count = 0
    with gzip.open(directory / "events.jsonl.gz", "rt", encoding="utf-8") as stream:
        header = json.loads(next(stream))
        if header.get("schemaVersion") != 1 or header.get("kind") != "header":
            raise ValueError("Unsupported full-match evidence schema")

        def events():
            nonlocal count
            for line in stream:
                event = json.loads(line)
                digest.update((event["canonical"] + "\n").encode("utf-8"))
                count += 1
                yield event

        actual, diagnostics = reduce_events(header, events())
    if count != header["eventCount"] or digest.hexdigest() != header["eventHash"]:
        raise ValueError("Raw event count/hash mismatch")
    expected = json.loads((directory / "java-statistics.json").read_text(encoding="utf-8"))
    compare(expected, actual)
    result = dict(eventHash=header["eventHash"], events=count, completedRounds=len(actual["rounds"]),
                  aborted=header["aborted"], diagnostics=diagnostics)
    if include_rounds:
        result["verifiedRounds"] = actual["rounds"]
    return result


def main():
    """Reconcile each series in a cohort and retain a machine-readable verification report."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cohort", type=Path)
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()
    directories = sorted(args.cohort.glob("series-*"))
    if not directories:
        parser.error("No series directories")
    results = {d.name: verify(d) for d in directories}
    text = json.dumps(results, indent=2, sort_keys=True) + "\n"
    if args.out:
        with args.out.open("x", encoding="utf-8") as stream:
            stream.write(text)
    print(f"Reconciled {len(results)} series: raw hashes, every Java metric, signed ledgers and scores.")


if __name__ == "__main__":
    main()
