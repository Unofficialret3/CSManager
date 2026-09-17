# H5 post-utility calibration — 2026-09-16

Independent rounds, not full matches. These measurements use eight implemented attributes; Composure awaits J.

## G1: complete win-rate curves

All five A players vary one attribute; all other attributes and B stay at 80. Same 2,000 seeds (42–2041) at every point. AWPING uses AWP; other curves use AK-47. Discipline uses identical Support roles and conflicting dispositions on both teams. Other curves have neutral dispositions and no assigned roles. Values below are A round-win percentages; pointwise Wilson intervals and setup hashes are in `curves.csv`.

| Map / side / attribute | 50 | 55 | 60 | 65 | 70 | 75 | 80 | 85 | 90 | Δ90−50 pp [paired 95% CI] |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| arena_01 / T / AIM | 16.75 | 18.45 | 18.65 | 20.95 | 22.50 | 23.35 | 25.55 | 25.40 | 29.05 | +12.30 [+10.20, +14.40] |
| arena_01 / T / RIFLING | 22.50 | 23.00 | 23.30 | 23.15 | 24.40 | 24.85 | 25.55 | 25.60 | 26.15 | +3.65 [+1.81, +5.49] |
| arena_01 / T / AWPING | 24.55 | 25.05 | 25.85 | 25.90 | 26.30 | 27.35 | 29.25 | 30.05 | 30.90 | +6.35 [+4.80, +7.90] |
| arena_01 / T / REACTION | 22.85 | 23.10 | 23.40 | 24.05 | 24.75 | 24.90 | 25.55 | 25.90 | 25.15 | +2.30 [+0.57, +4.03] |
| arena_01 / T / GAME_SENSE | 22.80 | 22.15 | 23.35 | 24.40 | 24.60 | 25.25 | 25.55 | 24.95 | 24.90 | +2.10 [-0.06, +4.26] |
| arena_01 / T / CONSISTENCY | 35.00 | 33.50 | 32.20 | 30.30 | 28.30 | 26.80 | 25.55 | 24.70 | 23.20 | -11.80 [-14.19, -9.41] |
| arena_01 / T / COMMUNICATION | 23.65 | 23.70 | 24.15 | 24.45 | 25.25 | 25.40 | 25.55 | 25.65 | 25.70 | +2.05 [+1.11, +2.99] |
| arena_01 / T / DISCIPLINE | 38.00 | 43.85 | 53.25 | 55.80 | 55.25 | 53.55 | 53.65 | 54.50 | 54.75 | +16.75 [+13.73, +19.77] |
| arena_01 / CT / AIM | 68.90 | 69.05 | 69.20 | 70.15 | 69.85 | 71.85 | 74.60 | 76.25 | 78.35 | +9.45 [+7.29, +11.61] |
| arena_01 / CT / RIFLING | 70.05 | 70.45 | 71.25 | 71.95 | 71.95 | 73.05 | 74.60 | 74.95 | 75.85 | +5.80 [+3.90, +7.70] |
| arena_01 / CT / AWPING | 66.05 | 68.05 | 68.00 | 69.45 | 69.90 | 70.65 | 70.70 | 71.50 | 72.80 | +6.75 [+4.90, +8.60] |
| arena_01 / CT / REACTION | 71.50 | 71.60 | 71.50 | 72.95 | 73.05 | 72.50 | 74.60 | 75.55 | 75.30 | +3.80 [+1.80, +5.80] |
| arena_01 / CT / GAME_SENSE | 68.35 | 69.40 | 69.05 | 70.45 | 71.75 | 72.05 | 74.60 | 76.15 | 76.65 | +8.30 [+6.16, +10.44] |
| arena_01 / CT / CONSISTENCY | 70.15 | 71.65 | 72.80 | 73.20 | 74.30 | 74.35 | 74.60 | 74.95 | 75.30 | +5.15 [+2.99, +7.31] |
| arena_01 / CT / COMMUNICATION | 74.80 | 74.65 | 74.35 | 74.30 | 74.30 | 74.50 | 74.60 | 74.70 | 74.60 | -0.20 [-1.90, +1.50] |
| arena_01 / CT / DISCIPLINE | 47.60 | 47.55 | 47.35 | 47.20 | 47.10 | 47.05 | 46.45 | 46.05 | 46.30 | -1.30 [-2.69, +0.09] |
| control_01 / T / AIM | 26.50 | 28.15 | 29.35 | 30.95 | 31.65 | 33.25 | 35.85 | 38.20 | 41.65 | +15.15 [+12.88, +17.42] |
| control_01 / T / RIFLING | 31.55 | 32.05 | 32.05 | 33.15 | 33.60 | 34.50 | 35.85 | 36.45 | 37.35 | +5.80 [+3.81, +7.79] |
| control_01 / T / AWPING | 35.50 | 35.55 | 36.50 | 37.60 | 38.45 | 39.50 | 40.75 | 41.40 | 42.60 | +7.10 [+5.41, +8.79] |
| control_01 / T / REACTION | 32.60 | 33.20 | 33.55 | 33.95 | 34.75 | 35.40 | 35.85 | 36.60 | 37.60 | +5.00 [+3.14, +6.86] |
| control_01 / T / GAME_SENSE | 28.25 | 29.60 | 30.60 | 31.95 | 33.40 | 34.10 | 35.85 | 36.75 | 38.45 | +10.20 [+7.98, +12.42] |
| control_01 / T / CONSISTENCY | 35.60 | 35.60 | 35.70 | 35.65 | 35.90 | 35.55 | 35.85 | 36.10 | 36.00 | +0.40 [-1.54, +2.34] |
| control_01 / T / COMMUNICATION | 37.30 | 37.15 | 37.60 | 37.30 | 36.20 | 35.25 | 35.85 | 37.00 | 37.35 | +0.05 [-2.08, +2.18] |
| control_01 / T / DISCIPLINE | 48.90 | 47.75 | 46.20 | 46.25 | 46.50 | 48.00 | 56.80 | 62.90 | 64.95 | +16.05 [+13.12, +18.98] |
| control_01 / CT / AIM | 51.90 | 52.80 | 54.50 | 57.00 | 58.60 | 61.50 | 63.00 | 65.55 | 69.15 | +17.25 [+14.91, +19.59] |
| control_01 / CT / RIFLING | 58.40 | 60.00 | 60.90 | 61.30 | 62.15 | 62.40 | 63.00 | 64.00 | 65.00 | +6.60 [+4.53, +8.67] |
| control_01 / CT / AWPING | 54.20 | 54.95 | 55.35 | 55.75 | 56.40 | 57.10 | 58.65 | 59.25 | 59.90 | +5.70 [+3.90, +7.50] |
| control_01 / CT / REACTION | 60.65 | 61.25 | 61.45 | 61.80 | 62.30 | 62.60 | 63.00 | 62.75 | 64.35 | +3.70 [+1.87, +5.53] |
| control_01 / CT / GAME_SENSE | 53.35 | 55.50 | 57.45 | 58.75 | 60.95 | 61.65 | 63.00 | 65.25 | 67.50 | +14.15 [+11.80, +16.50] |
| control_01 / CT / CONSISTENCY | 62.25 | 64.20 | 64.40 | 64.10 | 63.90 | 63.45 | 63.00 | 63.25 | 63.05 | +0.80 [-1.35, +2.95] |
| control_01 / CT / COMMUNICATION | 63.70 | 63.85 | 63.60 | 62.75 | 63.55 | 63.35 | 63.00 | 63.10 | 63.20 | -0.50 [-2.15, +1.15] |
| control_01 / CT / DISCIPLINE | 50.90 | 51.00 | 50.75 | 51.45 | 50.30 | 48.60 | 43.85 | 39.85 | 36.75 | -14.15 [-16.93, -11.37] |
| control_01 / CT / DISCIPLINE (anchor, n=5000) | 91.10 | 91.78 | 92.96 | 93.18 | 93.58 | 93.48 | 93.38 | 93.26 | 93.24 | +2.14 [+1.12, +3.16] |
| control_01 / T / DISCIPLINE (entry, n=5000) | 44.04 | 43.86 | 43.98 | 42.48 | 41.92 | 42.14 | 42.26 | 42.64 | 42.88 | -1.16 [-3.14, +0.82] |

Intervals are pointwise, not simultaneous across all curves. Different branches can desynchronize RNG draws; paired uncertainty is measured from actual seed outcomes. A nonsignificant endpoint is not proof of no mechanic, and adherence to a bad role assignment need not improve wins.

## G2: attribute effects

Counts below classify each fixture by whether its pointwise paired 95% endpoint interval excludes zero. These are fixture-specific observations, not simultaneous guarantees or universal skill rankings. Discipline includes the two additional role probes; other attributes have four map/side fixtures.

| Attribute | Positive endpoints | Negative endpoints | Unresolved endpoints |
|---|---:|---:|---:|
| AIM | 4 | 0 | 0 |
| RIFLING | 4 | 0 | 0 |
| AWPING | 4 | 0 | 0 |
| REACTION | 4 | 0 | 0 |
| GAME_SENSE | 3 | 0 | 1 |
| CONSISTENCY | 1 | 1 | 2 |
| COMMUNICATION | 1 | 0 | 3 |
| DISCIPLINE | 3 | 1 | 2 |

All eight implemented attributes have a resolved effect in at least one fixture. No attribute is removed and no new attribute mechanic is required by this pass.

The Arena T Consistency inversion is investigated separately in `UTILITY.md`; the flash-score ablation supports a policy interaction. Negative Discipline effects can reflect adherence to a poor assignment. Composure and Leadership remain outside these eight implemented attributes.

## F7: bounded weight experiment

10 predeclared candidates, 500 training seeds starting at 42, then the best mean loss on 500 untouched seeds starting at 100042. Loss averages squared residuals for KAST, survival, traded-death rate and multi-kill rate, scaled by max(cluster-CI half-width, 0.05). Opening time and all J-gated aggregates are excluded from selection. `weight-trials.json` retains every candidate and exact command.

| Candidate | Mean training loss |
|---|---:|
| baseline | 2.1298 |
| hold-belief-low | 1.7210 |
| hold-belief-medium | 1.7372 |
| hold-belief-high | 2.1060 |
| push-grouped | 2.0617 |
| trade-distance | 1.9591 |
| trade-belief-low | 1.9343 |
| fallback-health-low | 2.0794 |
| smoke-pressure-low | 1.4292 |
| smoke-pressure-high | 2.1268 |

## Independent confirmation and G3 comparisons

2,000 new seeds starting at 200042 per map/arm, including the user-built Map1 as a third geometry. Reference: 96 loadout-filtered rounds from 12 Mirage match maps; 2,000 whole-map bootstrap resamples. MATCH uses target ± max(asymmetric bootstrap extent, 5 percentage points); opening-time tolerance is 5 seconds. These bands are provisional practical tolerances, not claims that a synthetic map should reproduce Mirage. J-gated rows are shown for diagnosis and cannot justify coefficient changes.

| Map | Candidate | Metric | Sim | Demo | Demo 95% CI | Verdict |
|---|---|---|---:|---:|---|---|
| arena_01 | baseline | KAST | 0.6029 | 0.7438 | [0.7158, 0.7732] | OUT |
| arena_01 | baseline | Survival | 0.3518 | 0.3365 | [0.3050, 0.3678] | MATCH |
| arena_01 | baseline | Traded deaths (5 s) | 0.2739 | 0.2182 | [0.1840, 0.2477] | OUT |
| arena_01 | baseline | 2+ kills / player-round | 0.1830 | 0.1615 | [0.1462, 0.1747] | MATCH |
| arena_01 | baseline | Opening mean (s) | 1.0273 | 40.4850 | [34.7059, 45.0658] | OUT |
| arena_01 | baseline | Gun ADR | 71.6694 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| arena_01 | baseline | Round duration (s) | 5.8382 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| arena_01 | baseline | Plant rate | 0.0250 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| arena_01 | baseline | CT win rate | 0.7415 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| control_01 | baseline | KAST | 0.7130 | 0.7438 | [0.7158, 0.7732] | MATCH |
| control_01 | baseline | Survival | 0.3098 | 0.3365 | [0.3050, 0.3678] | MATCH |
| control_01 | baseline | Traded deaths (5 s) | 0.3545 | 0.2182 | [0.1840, 0.2477] | OUT |
| control_01 | baseline | 2+ kills / player-round | 0.1904 | 0.1615 | [0.1462, 0.1747] | MATCH |
| control_01 | baseline | Opening mean (s) | 2.5117 | 40.4850 | [34.7059, 45.0658] | OUT |
| control_01 | baseline | Gun ADR | 74.1386 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| control_01 | baseline | Round duration (s) | 27.8549 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| control_01 | baseline | Plant rate | 0.2745 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| control_01 | baseline | CT win rate | 0.6410 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| data/maps/Map1.json | baseline | KAST | 0.6716 | 0.7438 | [0.7158, 0.7732] | OUT |
| data/maps/Map1.json | baseline | Survival | 0.3547 | 0.3365 | [0.3050, 0.3678] | MATCH |
| data/maps/Map1.json | baseline | Traded deaths (5 s) | 0.2351 | 0.2182 | [0.1840, 0.2477] | MATCH |
| data/maps/Map1.json | baseline | 2+ kills / player-round | 0.1750 | 0.1615 | [0.1462, 0.1747] | MATCH |
| data/maps/Map1.json | baseline | Opening mean (s) | 17.2496 | 40.4850 | [34.7059, 45.0658] | OUT |
| data/maps/Map1.json | baseline | Gun ADR | 67.3298 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| data/maps/Map1.json | baseline | Round duration (s) | 62.9990 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| data/maps/Map1.json | baseline | Plant rate | 0.7230 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| data/maps/Map1.json | baseline | CT win rate | 0.2535 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| arena_01 | smoke-pressure-low | KAST | 0.6034 | 0.7438 | [0.7158, 0.7732] | OUT |
| arena_01 | smoke-pressure-low | Survival | 0.3502 | 0.3365 | [0.3050, 0.3678] | MATCH |
| arena_01 | smoke-pressure-low | Traded deaths (5 s) | 0.2735 | 0.2182 | [0.1840, 0.2477] | OUT |
| arena_01 | smoke-pressure-low | 2+ kills / player-round | 0.1841 | 0.1615 | [0.1462, 0.1747] | MATCH |
| arena_01 | smoke-pressure-low | Opening mean (s) | 1.0273 | 40.4850 | [34.7059, 45.0658] | OUT |
| arena_01 | smoke-pressure-low | Gun ADR | 71.8475 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| arena_01 | smoke-pressure-low | Round duration (s) | 6.2121 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| arena_01 | smoke-pressure-low | Plant rate | 0.0260 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| arena_01 | smoke-pressure-low | CT win rate | 0.7375 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| control_01 | smoke-pressure-low | KAST | 0.7189 | 0.7438 | [0.7158, 0.7732] | MATCH |
| control_01 | smoke-pressure-low | Survival | 0.3140 | 0.3365 | [0.3050, 0.3678] | MATCH |
| control_01 | smoke-pressure-low | Traded deaths (5 s) | 0.3023 | 0.2182 | [0.1840, 0.2477] | OUT |
| control_01 | smoke-pressure-low | 2+ kills / player-round | 0.1775 | 0.1615 | [0.1462, 0.1747] | MATCH |
| control_01 | smoke-pressure-low | Opening mean (s) | 3.2749 | 40.4850 | [34.7059, 45.0658] | OUT |
| control_01 | smoke-pressure-low | Gun ADR | 73.7336 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| control_01 | smoke-pressure-low | Round duration (s) | 44.8109 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| control_01 | smoke-pressure-low | Plant rate | 0.9885 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| control_01 | smoke-pressure-low | CT win rate | 0.2345 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| data/maps/Map1.json | smoke-pressure-low | KAST | 0.6730 | 0.7438 | [0.7158, 0.7732] | OUT |
| data/maps/Map1.json | smoke-pressure-low | Survival | 0.3532 | 0.3365 | [0.3050, 0.3678] | MATCH |
| data/maps/Map1.json | smoke-pressure-low | Traded deaths (5 s) | 0.2425 | 0.2182 | [0.1840, 0.2477] | MATCH |
| data/maps/Map1.json | smoke-pressure-low | 2+ kills / player-round | 0.1749 | 0.1615 | [0.1462, 0.1747] | MATCH |
| data/maps/Map1.json | smoke-pressure-low | Opening mean (s) | 17.4059 | 40.4850 | [34.7059, 45.0658] | OUT |
| data/maps/Map1.json | smoke-pressure-low | Gun ADR | 67.2480 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| data/maps/Map1.json | smoke-pressure-low | Round duration (s) | 64.0133 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| data/maps/Map1.json | smoke-pressure-low | Plant rate | 0.7010 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| data/maps/Map1.json | smoke-pressure-low | CT win rate | 0.2750 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |

## Weight decision

Retain the existing weights: the candidate does not pass the independent confirmation rule.

Seed-paired delta-method 95% CI on loss difference, conditional on the fixed reference sample; not a simultaneous interval or a bootstrap of the fitted selection process.

Require a resolved improvement on all three confirmation geometries; otherwise retain baseline weights. Held-out directional validation must also pass.

| Map | Loss change (candidate − baseline) | Paired 95% CI |
|---|---:|---|
| arena_01 | -0.0172 | [-0.0460, +0.0116] |
| control_01 | -1.2601 | [-1.5396, -0.9806] |
| data/maps/Map1.json | +0.0061 | [-0.0894, +0.1016] |

## Reference eligibility and remaining limits

Regulation excluding rounds 1/13; all ten at freeze end have armor > 0 and rifle/sniper inventory; exact states only. Loadout-based full-buy proxy includes saved equipment and light sniper/rifle buys; no spending-intent label is inferred.

The source manifest is `data/reference/cologne-mirage-v2/manifest.json`; v1 is not added again. Multipart scores/round counters/Steam IDs are audited. `reference.json` records accepted round IDs, exclusions, archive/neutral hashes, 2/3-second trade sensitivity and reversed-same-tick-order sensitivity. Raw archives stay under generated/reference/.

No missed-shot target, role intention, communication quality or player attribute is inferred from demo state. Level-A combat fitting remains unavailable under the existing contract: flash/recoil/penetration, target assignment and health-capping need controlled extraction. Head-hit observations already parked at Q are not promoted. Combat coefficients, the fixed aim movement ladder and the professional attribute anchor remain unchanged.

Smoke/flash AI is enabled with a fixed inventory; Molotov AI and hazard-aware routes remain deferred. Armor/economy/full matches, tactical calls, walking/stealth and official-map geometry remain separate capabilities. The exposed gaps require follow-up calibration; this report does not certify full professional realism.
