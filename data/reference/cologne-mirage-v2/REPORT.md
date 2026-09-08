# Cologne 2026 Mirage cohort v2

Extracted 2026-09-08: 12 match maps from 15 local recordings, all on build 14165.
The cohort includes Swiss-stage and playoff matches from June 13–21, not only playoffs.
All 287 rounds have complete 5v5 freeze-end rosters; no rounds were excluded.
All reconstructed team scores agree with the linked match pages. Dates, SHA-256 hashes,
part ordering, expected scores and roster anchors are recorded in `manifest.json`.

| Match source | Date | Mirage score | Files | Regulation rounds | OT rounds |
|---|---|---|---:|---:|---:|
| [9z vs FURIA](https://www.hltv.org/matches/2394997/9z-vs-furia-iem-cologne-major-2026) | 2026-06-18 | 9:13 | 2 | 22 | 0 |
| [BETBOOM vs FUT](https://www.hltv.org/matches/2394994/betboom-vs-fut-iem-cologne-major-2026) | 2026-06-15 | 13:7 | 1 | 20 | 0 |
| [Falcons vs Monte](https://www.hltv.org/matches/2394982/falcons-vs-monte-iem-cologne-major-2026) | 2026-06-13 | 13:10 | 1 | 23 | 0 |
| [FURIA vs Falcons](https://www.hltv.org/matches/2395002/furia-vs-falcons-iem-cologne-major-2026) | 2026-06-21 | 8:13 | 1 | 21 | 0 |
| [G2 vs Spirit](https://www.hltv.org/matches/2394998/g2-vs-spirit-iem-cologne-major-2026) | 2026-06-19 | 22:25 | 2 | 24 | 23 |
| [MOUZ vs FUT](https://www.hltv.org/matches/2394987/mouz-vs-fut-iem-cologne-major-2026) | 2026-06-14 | 7:13 | 1 | 20 | 0 |
| [Natus Vincere vs Falcons](https://www.hltv.org/matches/2394991/natus-vincere-vs-falcons-iem-cologne-major-2026) | 2026-06-14 | 13:7 | 1 | 20 | 0 |
| [Natus Vincere vs G2](https://www.hltv.org/matches/2394995/natus-vincere-vs-g2-iem-cologne-major-2026) | 2026-06-15 | 10:13 | 2 | 23 | 0 |
| [Natus Vincere vs The MongolZ](https://www.hltv.org/matches/2394979/natus-vincere-vs-the-mongolz-iem-cologne-major-2026) | 2026-06-13 | 13:6 | 1 | 19 | 0 |
| [Spirit vs 9z](https://www.hltv.org/matches/2394986/spirit-vs-9z-iem-cologne-major-2026) | 2026-06-13 | 16:13 | 1 | 24 | 5 |
| [Spirit vs Falcons](https://www.hltv.org/matches/2395001/spirit-vs-falcons-iem-cologne-major-2026) | 2026-06-20 | 13:8 | 1 | 21 | 0 |
| [Vitality vs MOUZ](https://www.hltv.org/matches/2394983/vitality-vs-mouz-iem-cologne-major-2026) | 2026-06-13 | 13:9 | 1 | 22 | 0 |

## Multipart and overtime audit

`p1`/`p2` means a recording continuation, not an overtime marker. Tick origins reset.
Parts are joined using the game round counter, with team membership anchored by Steam
IDs across halftime and every OT side switch. Missing, overlapping or unordered rounds,
changed rosters and inconsistent final scores cause an error instead of silent inclusion.

- 9z–FURIA: p1 rounds 1–7, p2 rounds 8–22; no OT.
- G2–Spirit: p1 rounds 1–13, p2 rounds 14–47; 23 OT rounds.
- Natus Vincere–G2: p1 rounds 1–22, p2 round 23; no OT.
- Spirit–9z: a single file contains rounds 1–29, including five OT rounds.

The first 24 rounds are regulation under this cohort’s MR12 format; round 25 onward
is overtime. The split uses the exported counter, never the parser’s derived `round`
field (which can be offset after a recording restart), nor the filename suffix.

## Descriptive observations

| Selection | Rounds | CT wins | T wins | CT share | Mean live duration | Median |
|---|---:|---:|---:|---:|---:|---:|
| all | 287 | 163 | 124 | 56.79% | 89.77s | 93.39s |
| regulation | 259 | 147 | 112 | 56.76% | 88.85s | 92.80s |
| overtime | 28 | 16 | 12 | 57.14% | 98.27s | 96.83s |

`targets.v2.json` contains 4,886 observed enemy firearm hurt events in 122 weapon/distance/armor buckets.
This target includes both regulation and OT; it is a descriptive head-hit share, not
a shot-hit probability or kill headshot rate. It remains gated at Q, with no fitted
constants. `summary.json` separately reports all/regulation/OT player and team metrics.
The previous final-only v1 is preserved; v2 includes its Mirage demo exactly once.
Do not combine v1 and v2 as independent samples.

These figures are round-weighted and cover freeze-end through round-end, not exit
frags after round-end. Economy, full-buy selection, missed-shot targets, movement,
penetration and within-match clustering remain limitations. Wilson intervals in the
underlying descriptive tables ignore clustering and are not calibration tolerances.
CT wins here use the actual side in each round, not the file-local initial T/CT team
label. Twelve selected maps do not establish universal Mirage balance. No combat
parameters were changed. See `coverage.json` for remaining D6 work.

## Reproduce

Install the pinned `tools/refstats/requirements.txt` into a virtual environment.
From the repository root, use new output directories:

```sh
python -m tools.refstats.run_manifest data/reference/cologne-mirage-v2/manifest.json --demo-root generated/reference/demos --out generated/reference/mirage-reproduced
python -m tools.refstats.cohort data/reference/cologne-mirage-v2/manifest.json generated/reference/mirage-reproduced --snapshot-out generated/reference/mirage-snapshot --version 2 --extracted-at 2026-09-08
```

The manifest runner verifies every input hash before parsing. The cohort command
audits the complete maps before building targets and writes the full manifest,
`summary.json`, `targets.v2.json` and `coverage.json`. All local raw events remain
under `generated/`; `.dem` files are explicitly ignored and none are tracked in Git.

Validation: 24 Python tests pass, including the live Java/Python golden test and
multipart regression tests. Gradle batch tests pass. Targets validate against the
reference schema. A complete second hash-checked extraction reproduced all 75 CSV
tables and all four snapshot JSON files byte-identically.
