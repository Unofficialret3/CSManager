# Gate 3 D6 capability and comparison review — 2026-09-29

The J series emits lifecycle, sides, economy, firearm damage, plants and outcomes.
The opt-in acceptance runner now records each player's **post-buy armor and primary
weapon at every `RoundStart`** in a separate versioned `round-loadouts.json` artifact.
This is observed gear before round play, not spending intent. It does not change the
event/replay schema or consume RNG. A fixed-seed BO3 retained the exact earlier event
hash across the observer change and passed serial/parallel/replay reconciliation.

The new gear field exposed a real cohort gap: among 43 completed rounds, 39 are
regulation non-pistol rounds, but **zero** have all ten players armored and carrying a
rifle/sniper. At most five of ten players met that condition in any round. The audited
professional Mirage reference has 96 such rounds. The shared metric path therefore
reports all nine comparisons as `N/A (missing input)`, rather than substituting the
39 unmatched simulator rounds or inventing zeros. Map geometry also differs.

## Inputs and reproduction

The professional source is the audited [Mirage-v2 cohort](../../data/reference/cologne-mirage-v2/REPORT.md):
12 complete match maps from 15 neutral extracts, with the full-buy proxy checked at
freeze end in 40 content-addressed telemetry archives. Its report is
`data/calibration/2026-09-22-pre-j/reference.json`, SHA-256
`f82b8c8fc732cdbc7e6735167af3fb225ae149ec99d9ae5169059558c751b904`.
The filter requires every player to have armor and a rifle/sniper; it does not infer
spending intent. The reference intervals resample match maps, not individual rounds.

From the repository root, with Java 25 and a **new** output directory:

```sh
./gradlew :batch:installDist
python3 -m tools.refstats.run_match_acceptance generated/d6-gate3-j-loadouts --count 1 --seed 1101100000
python3 -m tools.refstats.j_reference_compare generated/d6-gate3-j-loadouts/cohort --reference data/calibration/2026-09-22-pre-j/reference.json --out generated/d6-gate3-j-loadouts/comparison.json
python3 -m unittest discover -s tools/refstats -t . -v
```

The runner refuses to replace evidence. The comparison verifies canonical event
hashes, independently reconciles every J Java statistic in Python, projects those
same Python round facts through D6's existing `calibration_reference.measurements`,
then applies the regulation, pistol and all-ten gear filters. The 43-round BO3 event
hash was `fb0bae5119820d55684ed6d88a572d22f6e6cf4156e764242e9182ad43b7ff8a`,
identical to the run before loadout capture. The current comparison artifact is
`generated/d6-gate3-j-loadouts/comparison.json`; it records 39 rounds before and
zero after the loadout filter. The earlier unfiltered diagnostic artifact under
`generated/d6-gate3-j/` is retained as local, ignored evidence, not an acceptance result.

## Capability decision

Round lifecycle, economy, finite armor and exact post-buy armor/primary inventory
are now available for opt-in J comparison. The raw event stream still has no physical
shot count, discrete hitgroup or walking-conditioned accuracy; these remain explicit
`N/A (unsupported)`. No missing metric becomes zero. Gun ADR, duration, plants and CT
wins are measurable in J, but a full-buy reference comparison cannot be made from
this diagnostic seed. The bundled maps are also not Mirage, so timing, trade, plant
and side-win distributions are not geometry matched. J fire kills count in K/D but
cannot be firearm trades; the neutral demo reducer's trade definition differs there.
No fit or match verdict is justified from the zero selected rounds.

For any future distributional fit, declare a J cohort with comparable gear and
map conditions, or separately audit which metrics tolerate those differences.
Do not change the buy policy to make this reference table look closer: that policy's
behavior belongs to Gate 4.

## Follow-up gear-overlap audit (2026-09-29)

The [gear-coverage probe](../../tools/refstats/d6_gear_coverage.py) reads the J
post-buy snapshots and the audited Mirage neutral extracts, verifies every source
demo identity and freeze-state CSV SHA-256, then counts players with armor and a
rifle/sniper in each regulation non-pistol round. Reproduce it with:

```sh
python3 -m tools.refstats.d6_gear_coverage generated/d6-gate3-j-loadouts/cohort/series-0001/round-loadouts.json
python3 -m unittest tools.refstats.test_d6_gear_coverage -v
```

| Armored rifle/sniper players | J rounds | Mirage rounds |
| ---: | ---: | ---: |
| 0 | 5 | 0 |
| 1 | 9 | 0 |
| 2 | 8 | 1 |
| 3 | 10 | 4 |
| 4 | 6 | 27 |
| 5 | 1 | 33 |
| 6–9 | 0 | 74 |
| 10 | 0 | 96 |

The reference has **235** regulation non-pistol rounds with complete exact
freeze-end gear across 15 recording parts / 12 match maps; zero states are
missing. The J run has **39** such rounds. A count-only overlap exists for 25 J
rounds and 65 Mirage rounds at counts 2–5, but the distributions are sharply
different, with only five reference rounds at counts 2–3. The 14 J rounds at
counts 0–1 have no Mirage counterpart. Matching a count would still leave the
weapons, side economy, tactics and map geometry unmatched. No nine-metric
comparison or fit verdict has been promoted from this overlap audit.

**Gate 3 D6 decision (project owner, 2026-09-29): accepted as a capability audit.**
The independently reconciled metric path, loadout observer and honest `N/A`
comparisons meet the revised manager-game scope. The current data do not supply
a same-map, gear-matched cohort, so no external fit or distributional realism
claim is made. That work remains in Gate 4, including the buy-policy review.
