# Gate 4 firearm-impact pipeline pilot

The [capture protocol](../../../docs/j/gate4-impact/PROTOCOL.md) was checked
on two frozen control units using the observer-enabled runtime. Both
canonical event, Java statistics and replay hashes exactly match the
original untreated control. Independent Python reconciliation joined every
impact to its ordered firearm-damage event and verified post-buy-to-impact
armor depletion. A second driver invocation successfully resumed both
completed ledgers without writing duplicate observations. The final report
then rechecked both units, all input signatures and frozen source/runtime
identity.

| Pilot | Seed | Completed rounds | Exact joined firearm impacts |
| --- | ---: | ---: | ---: |
| Map1 BO1 | 4204100000 | 29 | 611 |
| Active BO3 | 4204200000 | 36 | 750 |

The [exact pilot report](IMPACT-PILOT.json.txt) has SHA-256
`550a81b393a6dd98c165512c6b1510eb45301438b35a4f716ae106967fef9ab1`.
The [two exact signatures](IMPACT-PILOT-SIGNATURES.jsonl.gz) have SHA-256
`92371e98199dfb76c656458653dc26826f72c485e46ac8a0c378a45bdcaf12ac`. The [runtime/source snapshot](IMPACT-PILOT-RUNTIME.json.txt)
and [pilot-only manifest](IMPACT-PILOT-MANIFEST.json.txt) retain the executable,
content, source and declared unit identities. Large pilot sidecars remain in
`generated/gate4-impact-driver-pilot/capture-v2/`.

The BO3 pilot also preserves separate Map1 and Map2 cells and explicitly
lists its unplayed registered maps. Map labels come from the exact-hash
replay setup using the lifecycle pool index. The review-driven map-cell
fix and complete analysis-dependency freeze were checked in this fresh pilot.

These units validate the pipeline and are excluded from acceptance estimates.
Each arm contains one unit, so its intervals are null and its rates are not
population findings. Core tests also prove observation-on/off event and
subsequent RNG identity, before-hit armor depletion, one-sided sight, full
blindness, immutable support and latest-tick clearing. The full Java/Javadoc
run passed 1,181 tests with zero failures or skips. No production change was
made in the combat, perception or AI folders.
Python verification passed 113 tests with one existing optional-dependency
skip. The review found no remaining issues after the map-cell and dependency
freeze corrections.

The next step is the complete 3,700-series capture and fresh final reduction.
Impact armor and opening visibility remain unreported at population scale
until that completes. Effective smoke occlusion, distinct useful flash throws,
exposed stopping time and useful bomb coverage require separate observers.
