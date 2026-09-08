# September 8, 2026: side-bias investigation and trade correction

These are independent C5 rounds, not full matches or CS balance estimates. Inputs:
bundled average rosters, arena_01, shared AK-47, no armor, default rules, parallel
runner. Seeds start at 42. No combat coefficients were tuned.

## Matched-seed before/after (1,000 rounds per row)

| Team A side | A wins before trade correction | A wins after | Plants before → after |
|---|---:|---:|---:|
| CT | 1,000 | 1,000 | 0 → 0 |
| T | 509 | 510 | 166 → 167 |

Every A=CT round ended at the 115-second timeout. The wound correction changes
real survivor health and damage attribution, but does not explain this imbalance.

## Cause and controlled comparison

Spawn coordinates are selected by **side and slot**, not the A/B label. However,
PlaceholderAi cycles GO_A, GO_B, HOLD across the combined A-then-B list:

| Team | Slot commands |
|---|---|
| A | GO_A, GO_B, HOLD, GO_A, GO_B |
| B | HOLD, GO_A, GO_B, HOLD, GO_A |

The first T carries the bomb. Thus B=T has a stationary HOLD carrier, whereas A=T
has a GO_A carrier. The AI never picks up dropped bombs. CT wins on timeout without
needing to eliminate the opponents; stationary survivors can therefore turn missing
objective behavior into an overwhelming result. This is a concrete scenario defect,
not evidence that the duel model grants CT a hidden statistical buff.

For a controlled diagnostic only, the same runner supplied PlaceholderAi with players
ordered T-first, CT-second, preserving within-side slot order. Round player IDs,
spawns, stats, weapon, rules and seeds stayed unchanged. This gives each side the same
command pattern regardless of whether it is labeled A or B. The production runner
was not changed to use this policy.

| After trade fix; 10,000 rounds, seeds 42–10041 | A wins | T plants |
|---|---:|---:|
| Production, A=T | 5,353 (53.53%) | 1,862 |
| Production, A=CT | 10,000 (100%) | 0 |
| Controlled AI order, A=T | 5,353 (53.53%) | 1,862 |
| Controlled AI order, A=CT | 4,647 (46.47%) | 1,862 |

Under the controlled policy, relabeling teams gives exactly complementary win totals.
That isolates command assignment as the large label-dependent effect. Remaining T/CT
differences still combine map geometry, assigned routes, objective rules and placeholder
behavior; they do not measure intrinsic combat balance. These default-input results
need not exactly reproduce runs with other rosters, weapons or seed ranges.

Facing currently follows movement (initially east). Either player's sight cone can
trigger contact, but both initial duel expectations are fixed at 0.5. Therefore this
runner does not yet translate being caught looking away into a surprise reaction penalty.
Trades use range/LOS eligibility. Those are separate perception/AI improvements, not
parameters to tune to force the current aggregate win rate toward 50%.

**Superseded (2026-09-08, later the same day):** E1/E2 replaced the flat 0.5
expectation with a real per-player belief state (`engine.perception`) — a duel's
`expectation` now depends on whether that side had already seen, heard, or been told
about the opponent's current zone, not a constant. "Being caught looking away" doesn't
translate into a surprise penalty in the geometric sense described above (facing still
only gates contact via `SightCone`, per C3/F1), but not knowing an opponent was there at
all now does. The side-bias measurements above (command-assignment order, not combat)
are unaffected by this change and remain the current explanation for this file's
numbers; see `DECISIONS.md`'s "E1/E2" entry for the belief-state design.

## Next measurement prerequisite

Before D5 calibration, make placeholder command assignment independent of A/B labels
and add a side-swap regression. Keep bomb pickup and actual looking/expectation decisions
in F1's AI work. Then measure both orientations and multiple seeds/maps. A perfectly
50/50 result on this one arena is not a sensible calibration target by itself.

Reproduce production measurements after `./gradlew :batch:installDist`:

```sh
batch/build/install/batch/bin/batch --n 10000 --seed 42 --a-side CT --out generated/ct.csv
batch/build/install/batch/bin/batch --n 10000 --seed 42 --a-side T --out generated/t.csv
```

## D5 completed: production correction and paired comparison

The preceding production-assignment limitation is now fixed in the **batch runner**.
It supplies the existing AI with T slots first, then CT slots, exactly as in the
controlled diagnostic. Engine combat coefficients and AI implementation are unchanged.
The regression swaps unequal rosters between A/B labels while preserving physical
sides and checks each seed's outcomes, duration, plants, kills, deaths and damage.

A new production run with 10,000 seeds (42–10041), the same average rosters and AK-47,
gives A=T 5,353 wins and A=CT 4,647 wins. The previous 100% A-as-CT timeout artifact is
gone. These remain placeholder-tactics measurements, not real-CS target distributions.

D5 also ran an explicit paired variant: all five A players' Aim changed from 50 to
75.5, all other inputs held fixed, A=T. Each arm ran the same 10,000 seeds.

| Paired statistic | Observed |
|---|---:|
| Baseline A wins | 5,353 (53.53%) |
| Variant A wins | 9,931 (99.31%) |
| Gained wins | 4,587 |
| Lost wins | 9 |
| Unchanged win/loss outcomes | 5,404 |
| Mean paired difference | +45.78 percentage points |

The nine adverse pairs illustrate why a higher aggregate skill result does not imply
an improvement on every seed: changed engagements and branches can alter later RNG
consumption. The steep aggregate response is a measurement for future calibration,
not evidence of a realistic skill curve. No coefficients were tuned in D5.

Local generated artifacts (ignored by Git): `generated/d5/variant-a.json`,
`generated/d5/paired.csv` and `generated/d5/ct*.csv`. The variant is the bundled A roster
with only every player's `aim` set to 75.5. Reproduce the comparison with:

```sh
batch/build/install/batch/bin/batch --compare-a generated/d5/variant-a.json --n 10000 --seed 42 --out generated/d5/paired.csv
```

Same-seed pairing is enforced by the API and validated on reports. Different branches
may still desynchronize the random draws. D5 therefore implements seed-level Common
Random Numbers without claiming guaranteed variance reduction or event-level coupling.


## D6 pipeline validation (September 8, 2026)

Python independently reproduces all Java player/team/duration report metrics for
64 T/AK rounds (seed 42) and 64 CT/AWP rounds (seed -1041), within 1e-7 export rounding.
The CI matrix now runs this live golden test. This is an implementation check, not
an actual-vs-professional balance result. A public demoparser test demo additionally
exercised the real parser: nine complete Mirage rounds were exported and reduced.
No measurements from that nonprofessional fixture are calibration targets. Acquisition
of professional files is blocked by HTTP 403 from the direct HLTV request; real targets
and meaningful calibration comparisons remain pending those files and extraction gaps.

## First professional demos (2026-09-08)

The user supplied all three Cologne final demos, resolving the earlier download blocker.
All 63 rounds were accepted; reconstructed scores are 8:13 on every map.
[The extraction report](data/reference/cologne-final-mirage-v1/REPORT.md) records actual
side wins, live durations, exclusions, hashes and reproduction commands. The first
versioned Mirage snapshot is descriptive only, with 21 rounds; other maps are kept
separate. No calibration or actual-vs-sim fit is claimed. D6 remains partially open.

## Expanded Mirage cohort (2026-09-08)

[Mirage v2](data/reference/cologne-mirage-v2/REPORT.md) covers 12 maps / 15 files /
287 complete rounds from the Cologne Major, including Swiss and playoff matches.
All reconstructed scores match the recorded match-page expectations. Multipart
recordings have contiguous, non-overlapping game round numbers; persistent Steam IDs
keep team identities stable across parts and side switches.

Regulation: 259 rounds, CT 147 / T 112 (56.76% CT); mean live duration 88.85 s.
Overtime: 28 rounds, CT 16 / T 12; mean 98.27 s. The 4,886 conditional head-hit
observations remain descriptive and gated, with no coefficient changes. This larger
cohort improves coverage but does not resolve full-buy filters or clustered uncertainty.
