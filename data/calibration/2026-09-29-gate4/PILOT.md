# Gate 4 active-pool pipeline pilot — 2026-09-29

The [predeclared protocol](PROTOCOL.md) used source commit `b735be9a4ded737d8af8d723f4d83282585247f8`,
`data/match-pools/active-v1.json` (SHA-256
`58140346f3c31e7fb97b9bae5e7e0111d9aef5b9e9e26507f09687807c1f2ad1`),
and 266 content-addressed repository JSON files. The engine/batch jar SHA-256
values were respectively
`38e3d75390658d3bcaae80574082b69d7e36dcdba596262f888ddcc08ee46d45`
and `78f40846b6dcce8989ca1b1b95044cf63cf0ccf9b63c070a9fec6662fd0416e3`.
The full manifest, frozen jars, raw events and independent reductions are retained
locally under `generated/gate4-pilot-4204000000/` (ignored by Git; 5.2 MiB).

Command:

```sh
python3 -m tools.refstats.run_match_acceptance generated/gate4-pilot-4204000000 --count 3 --seed 4204000000 --pool data/match-pools/active-v1.json
```

| Seed | Rounds | Event SHA-256 |
| ---: | ---: | --- |
| 4204000000 | 38 | `3b0982a299ce7c71b85c23b40f116c6005e52eb6082fbfb0d6544b1fa4e4e876` |
| 4204000001 | 46 | `0c6aff5681eafef11cf594148d3aa713709ab524876fccdc9f94f1dec71ac3ee` |
| 4204000002 | 66 | `ea1fd2592e9d768952e5d7e3e8dc82466123069fd3557c489daf905def579f88` |

**Pipeline result:** 3/3 completed, zero aborts; every one-tick replay and
two-worker parallel signature matched serial; Python reconciled all 150
completed rounds, 121,299 raw events, scores, player statistics and signed
economy. Jar and JSON content hashes remained stable. A missing external-pool
file was separately rejected before an output directory was created.

The three-series diagnostic totals were 112 plants, 43 defuses, 69 explosions,
31 elimination outcomes and 7 timeouts; 37 utility throws and no OT rounds.
The earlier diagnostic-pool cohort had only two defuses among 467 plants.
The active-pool difference is a **question for the full campaign**, not proof
that retakes are fixed: maps, tactic templates, cohort size and series mix differ.
No gameplay or tuning parameter changed. These pilot seeds are excluded from
training, validation and confirmation.
