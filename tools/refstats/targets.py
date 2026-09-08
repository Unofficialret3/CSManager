"""Build versioned, explicitly partial reference observations from professional demo exports.

Never turns parser fixtures, missing conditioning or empty buckets into real targets.
No coefficients are fitted; missing planned rows are enumerated in coverage.json.
"""
import argparse
from collections import defaultdict
from datetime import date
import json
from pathlib import Path
from .extract_sim import boolean, load, number
from .metrics import wilson

FIREARMS = {"ak47", "m4a1", "m4a1_silencer", "awp", "ssg08", "aug", "sg556", "famas", "galilar",
            "glock", "usp_silencer", "hkp2000", "p250", "deagle", "elite", "fiveseven", "tec9", "cz75a", "revolver",
            "mac10", "mp9", "mp7", "mp5sd", "ump45", "p90", "bizon", "scar20", "g3sg1"}


def collect(directories):
    """Require professional provenance, one event/map/build and distinct demo content."""
    datasets=[load(p) for p in directories]
    if not datasets: raise ValueError("No datasets")
    seen=set();cohort=None
    for data in datasets:
        s=data["source"]
        if s.get("source")!="demo" or s.get("sampleKind")!="professional":
            raise ValueError("Only professional demos may produce reference targets")
        if not s.get("matchUrl","").startswith("https://") or not s.get("event"):
            raise ValueError("Missing professional event/match provenance")
        date.fromisoformat(s["playedAt"])
        if s.get("gameBuild") in (None,"unknown",""):
            raise ValueError("A common known patch/build is required for this cohort")
        key=(s["event"],s["map"],s["gameBuild"])
        if cohort is not None and key!=cohort: raise ValueError("Mixed event, map or patch")
        cohort=key
        sha=s["demoSha256"]
        if len(sha)!=64 or any(c not in "0123456789abcdef" for c in sha) or sha in seen:
            raise ValueError("Invalid/duplicate demo SHA-256")
        seen.add(sha)
    return datasets


def observations(datasets):
    """Count per-hit head groups by weapon/distance/armor, excluding utility and friendly damage."""
    buckets=defaultdict(lambda:[0,0])
    for data in datasets:
        roster={(p["round_id"],p["player_id"]):p for p in data["players"]}
        for e in data["damages"]:
            a=roster.get((e["round_id"],e["attacker_id"])); b=roster[e["round_id"],e["victim_id"]]
            if not a or a["team"]==b["team"] or boolean(e["is_utility"]) or e["weapon"] not in FIREARMS: continue
            if e.get("distance","")=="" or e.get("victim_armored","")=="" or e.get("hitgroup","")=="": continue
            d=number(e["distance"])
            if not 0<=d<1250: continue
            low=int(d//250)*250
            key="%s|%d-%d|%s"%(e["weapon"],low,low+250,"armored" if boolean(e["victim_armored"]) else "unarmored")
            buckets[key][0]+=e["hitgroup"]=="head"
            buckets[key][1]+=1
    return buckets


def build(directories, output, version, extracted_at):
    """Write an immutable partial target snapshot and manifest; never claim D6 completion."""
    datasets=collect(directories)
    buckets=observations(datasets)
    if not buckets: raise ValueError("No observed conditional headshot samples")
    if version<1: raise ValueError("Target version must be positive")
    date.fromisoformat(extracted_at)
    source=datasets[0]["source"]
    dates=sorted(d["source"]["playedAt"] for d in datasets)
    shaped=[]
    for key,(heads,n) in sorted(buckets.items()):
        lo,hi=wilson(heads,n)
        shaped.append(dict(key=key,n=n,value=heads/n,ci95Low=lo,ci95High=hi))
    # Park at Q: this descriptive hit mixture has not controlled flashes/recoil/selection,
    # so it must not be used to fit C3 simply because it has an attribute anchor.
    row=dict(id="headshot_share_observed",metric="Head hitgroup share of enemy firearm damage events",unit="fraction",
             level="A",tier="T0",gateBlock="Q",simMetricRef="",fitsConstants=[],
             anchorAssumption="No fitting allowed. Future level fit must state aim=rifling=awping=80 and re-check at Q.",
             definitionNotes="Descriptive only: flashes, recoil, penetration and player selection are not controlled. Hit events are not shots. Wilson bounds ignore clustering and are descriptive, not fit tolerances.",
             provenance=dict(sourceType="demo",sourceDetail=source["event"],map=source["map"],dateRange=dates[0]+"/"+dates[-1],
                             gameBuild=source["gameBuild"],tool="demoparser2",toolVersion=source["parser"]["version"],extractedAt=extracted_at),
             filter="complete non-warmup 5v5 rounds; enemy firearm damage; known armor and 3D distance in [0,1250); per weapon",
             n=sum(b["n"] for b in shaped),shape=dict(kind="bucketed",conditionedOn=["weapon","distance_units","armor_state"],buckets=shaped,ciMethod="wilson"),
             tolerance=dict(halfWidth=0,rationale="No pass/fail calibration: descriptive observation is gated until a validated fit design exists."))
    targets=dict(schemaVersion=1,targetsVersion=version,createdAt=extracted_at,manifest="manifest.json",
                 notes="PARTIAL descriptive extraction. Not a complete D6 reference set; see coverage.json. No combat fitting authorized by these rows.",targets=[row])
    manifest=dict(manifestVersion=1,targetsVersion=version,event=source["event"],map=source["map"],gameBuild=source["gameBuild"],
                  parser=source["parser"],demos=[dict(demoFile=d["source"]["demoFile"],sha256=d["source"]["demoSha256"],
                                                    matchUrl=d["source"]["matchUrl"],playedAt=d["source"]["playedAt"],rounds=len(d["rounds"])) for d in datasets])
    coverage=dict(complete=False,available=[row["id"]],missing={
        "conditional_hit_rates":"Missed-shot target assignment and movement classification unavailable.",
        "damage_and_interval_fits":"Need penetration, recoil, target-health and engagement filters before fitting.",
        "T1_T3_T5":"Round metrics available via metrics.py; audited regulation/overtime cohorts via cohort.py. Full-buy selection and clustered uncertainty remain to implement.",
        "T2":"Raw utility events retained; causal flash assists and utility selection not yet implemented.",
        "T4":"Continuous zone trajectories and map annotations not yet available."})
    output=Path(output)
    if output.exists(): raise ValueError("Reference snapshots are immutable; choose a new output directory/version")
    output.mkdir(parents=True)
    for name,value in (("targets.v%d.json"%version,targets),("manifest.json",manifest),("coverage.json",coverage)):
        (output/name).write_text(json.dumps(value,indent=2,allow_nan=False)+"\n",encoding="utf-8")
    return targets


def main():
    """Build only observed, traceable rows; unavailable planned targets remain explicit."""
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("directories",nargs="+");p.add_argument("--out",required=True)
    p.add_argument("--version",type=int,required=True);p.add_argument("--extracted-at",required=True)
    args=p.parse_args();build(args.directories,args.out,args.version,args.extracted_at)


if __name__=="__main__": main()
