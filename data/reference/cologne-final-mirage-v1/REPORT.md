# Cologne 2026 final: first professional reference extraction

Extracted 2026-09-08 with demoparser2 0.42.0, game build 14165, 64 ticks/s.
Source: [FURIA vs Falcons, June 21 final](https://www.hltv.org/matches/2395002/furia-vs-falcons-iem-cologne-major-2026).
User supplied the three local demos. Reconstructed team scores agree with the match page.

| Map | Complete rounds | FURIA : Falcons | CT round wins | T round wins | Mean live duration (s) | Live deaths / raw deaths |
|---|---:|---:|---:|---:|---:|---:|
| Mirage | 21 | 8 : 13 | 12 | 9 | 83.0863 | 133 / 134 |
| Anubis | 21 | 8 : 13 | 6 | 15 | 100.2388 | 139 / 140 |
| Inferno | 21 | 8 : 13 | 12 | 9 | 100.4323 | 135 / 136 |

No rounds were excluded. Each round has ten live freeze-end roster snapshots.
Metrics cover freeze-end through round-end, inclusive; each demo has one death outside
those windows. These are not HLTV full-match ADR/KAST definitions. Stable team labels
T/CT in metrics identify the initial roster, not the side after halftime. The table's
CT/T wins instead use the actual winning side in each round.

Only Mirage enters this version's reference snapshot; maps are not pooled.
The head-hit observation contains 317 enemy firearm hurt events at known 3D distances
below 1250 units, bucketed by weapon, distance and armor. Its denominator is hurt events,
not fired shots or kills. Wilson intervals describe these observations and ignore
within-player/round clustering. Small buckets and one match cannot support a parameter fit.
`coverage.json` explicitly lists the remaining D6 gaps. No engine coefficients changed.

The adapter explicitly requests entity-derived round start/end events even when native
event discovery omits them. It pairs ends with unique live tick windows because native
and derived events use different round counters and winner encodings. Same-tick damage
precedes deaths by normalization policy; original cross-type network order is unavailable.

## Reproduce Mirage

From the repository root, with `tools/refstats/requirements.txt` installed:

```sh
python -m tools.refstats.run_manifest data/reference/cologne-final-mirage-v1/manifest.json --demo-root generated/reference/demos --out generated/reference/reproduced-v1
python -m tools.refstats.metrics generated/reference/reproduced-v1/04f26f0f092f24fd13e7939dc56e72a3783a61872500b97b09810ed5a2363697 --out generated/reference/reproduced-v1-metrics.json
```

Original neutral exports and metrics are under `generated/reference/cologne-final-{map}`
and `generated/reference/cologne-final-{map}-metrics.json`; raw events remain local.
The manifest pins Mirage's SHA-256. Other input hashes, retained here for audit:

- Anubis: `89907025d5d5c3d05ef7859d8437303cc83ff1be0be8bb3c92e14c6a774c5fa8`
- Inferno: `374b2f600880e2f8b0437314924b3745c2b0d32e63d53abbedd8bfd52ab8b0b8`

Validation: all 18 Python tests passed, including the live Java/Python golden test;
Gradle batch tests passed. The actual target snapshot validates against targets.schema.json.
A second extraction through the hash-checked manifest reproduced all five Mirage CSV
tables byte-identically.
