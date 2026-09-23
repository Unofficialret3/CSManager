# Pre-J no-plan calibration control — 2026-09-22

Independent rounds, not full matches. These measurements use eight implemented attributes; Composure awaits J.

## G1: complete win-rate curves

All five A players vary one attribute; all other attributes and B stay at 80. Same 2,000 seeds (3000000–3001999) at every point. AWPING uses AWP; other curves use AK-47. Discipline uses identical Support roles and conflicting dispositions on both teams. Other curves have neutral dispositions and no assigned roles. Values below are A round-win percentages; pointwise Wilson intervals and setup hashes are in `curves.csv`.

| Map / side / attribute | 50 | 55 | 60 | 65 | 70 | 75 | 80 | 85 | 90 | Δ90−50 pp [paired 95% CI] |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| arena_01 / T / AIM | 8.00 | 12.75 | 18.95 | 26.15 | 32.55 | 39.15 | 44.60 | 51.70 | 58.80 | +50.80 [+48.42, +53.18] |
| arena_01 / T / RIFLING | 31.75 | 34.55 | 37.10 | 39.15 | 40.45 | 42.45 | 44.60 | 47.80 | 49.65 | +17.90 [+15.31, +20.49] |
| arena_01 / T / AWPING | 43.05 | 44.30 | 44.70 | 44.00 | 43.65 | 43.30 | 44.95 | 45.35 | 45.00 | +1.95 [-0.32, +4.22] |
| arena_01 / T / REACTION | 31.85 | 35.25 | 37.50 | 38.75 | 40.25 | 41.80 | 44.60 | 47.90 | 50.35 | +18.50 [+15.98, +21.02] |
| arena_01 / T / GAME_SENSE | 27.05 | 29.70 | 31.75 | 34.95 | 37.65 | 41.05 | 44.60 | 47.20 | 50.95 | +23.90 [+21.13, +26.67] |
| arena_01 / T / CONSISTENCY | 43.20 | 44.20 | 44.30 | 45.05 | 45.05 | 44.55 | 44.60 | 44.50 | 43.90 | +0.70 [-2.13, +3.53] |
| arena_01 / T / COMMUNICATION | 40.65 | 40.90 | 42.25 | 42.20 | 42.60 | 43.15 | 44.60 | 44.95 | 44.50 | +3.85 [+1.76, +5.94] |
| arena_01 / T / DISCIPLINE | 24.25 | 24.85 | 25.10 | 25.15 | 25.30 | 25.20 | 25.90 | 25.90 | 27.25 | +3.00 [+1.29, +4.71] |
| arena_01 / CT / AIM | 32.60 | 35.20 | 37.15 | 41.80 | 45.40 | 50.15 | 54.35 | 57.45 | 62.80 | +30.20 [+27.45, +32.95] |
| arena_01 / CT / RIFLING | 45.40 | 47.45 | 48.70 | 50.00 | 50.90 | 52.05 | 54.35 | 55.75 | 57.05 | +11.65 [+9.19, +14.11] |
| arena_01 / CT / AWPING | 50.65 | 52.30 | 53.45 | 54.70 | 55.60 | 56.00 | 57.00 | 58.55 | 60.10 | +9.45 [+7.51, +11.39] |
| arena_01 / CT / REACTION | 42.55 | 43.90 | 43.65 | 45.75 | 48.40 | 51.00 | 54.35 | 56.85 | 59.75 | +17.20 [+14.55, +19.85] |
| arena_01 / CT / GAME_SENSE | 38.55 | 41.15 | 42.30 | 45.35 | 48.00 | 51.05 | 54.35 | 57.65 | 61.05 | +22.50 [+19.72, +25.28] |
| arena_01 / CT / CONSISTENCY | 60.50 | 59.30 | 58.75 | 57.30 | 55.35 | 54.05 | 54.35 | 54.80 | 54.50 | -6.00 [-8.79, -3.21] |
| arena_01 / CT / COMMUNICATION | 58.95 | 59.40 | 59.65 | 60.45 | 59.95 | 55.05 | 54.35 | 54.05 | 54.65 | -4.30 [-7.06, -1.54] |
| arena_01 / CT / DISCIPLINE | 75.95 | 76.15 | 76.20 | 76.30 | 76.05 | 76.30 | 76.30 | 75.90 | 75.75 | -0.20 [-1.46, +1.06] |
| control_01 / T / AIM | 26.80 | 28.85 | 30.35 | 33.05 | 35.65 | 39.35 | 44.00 | 47.60 | 50.25 | +23.45 [+21.06, +25.84] |
| control_01 / T / RIFLING | 35.80 | 36.55 | 37.75 | 39.10 | 40.35 | 41.85 | 44.00 | 45.05 | 46.30 | +10.50 [+8.33, +12.67] |
| control_01 / T / AWPING | 37.20 | 38.40 | 39.20 | 40.20 | 41.40 | 42.30 | 43.80 | 44.80 | 45.70 | +8.50 [+6.56, +10.44] |
| control_01 / T / REACTION | 38.45 | 39.10 | 39.30 | 40.55 | 42.20 | 42.50 | 44.00 | 44.70 | 46.00 | +7.55 [+5.58, +9.52] |
| control_01 / T / GAME_SENSE | 29.60 | 32.00 | 33.75 | 35.20 | 37.05 | 40.40 | 44.00 | 47.15 | 48.00 | +18.40 [+15.96, +20.84] |
| control_01 / T / CONSISTENCY | 42.85 | 42.85 | 43.70 | 45.30 | 44.75 | 44.10 | 44.00 | 43.15 | 43.30 | +0.45 [-1.79, +2.69] |
| control_01 / T / COMMUNICATION | 41.00 | 41.70 | 41.65 | 42.05 | 42.35 | 43.30 | 44.00 | 44.05 | 44.40 | +3.40 [+1.08, +5.72] |
| control_01 / T / DISCIPLINE | 49.95 | 48.20 | 47.30 | 47.80 | 47.05 | 47.00 | 45.95 | 43.90 | 41.60 | -8.35 [-10.80, -5.90] |
| control_01 / CT / AIM | 40.75 | 42.60 | 44.70 | 47.50 | 50.70 | 53.55 | 57.95 | 61.25 | 65.60 | +24.85 [+22.26, +27.44] |
| control_01 / CT / RIFLING | 50.45 | 51.10 | 52.05 | 53.40 | 54.80 | 55.60 | 57.95 | 59.50 | 60.75 | +10.30 [+8.02, +12.58] |
| control_01 / CT / AWPING | 45.00 | 46.55 | 48.75 | 49.90 | 50.90 | 52.20 | 54.30 | 54.50 | 56.20 | +11.20 [+9.21, +13.19] |
| control_01 / CT / REACTION | 52.15 | 53.05 | 54.35 | 55.30 | 55.45 | 56.15 | 57.95 | 59.20 | 59.75 | +7.60 [+5.56, +9.64] |
| control_01 / CT / GAME_SENSE | 45.35 | 46.50 | 47.30 | 49.80 | 52.45 | 54.85 | 57.95 | 60.65 | 63.35 | +18.00 [+15.42, +20.58] |
| control_01 / CT / CONSISTENCY | 56.60 | 57.25 | 57.35 | 57.55 | 57.60 | 56.80 | 57.95 | 57.90 | 57.05 | +0.45 [-1.86, +2.76] |
| control_01 / CT / COMMUNICATION | 57.45 | 58.40 | 59.35 | 59.25 | 58.45 | 58.25 | 57.95 | 57.70 | 56.70 | -0.75 [-2.85, +1.35] |
| control_01 / CT / DISCIPLINE | 52.45 | 52.70 | 52.75 | 52.90 | 52.80 | 52.90 | 52.40 | 52.45 | 52.40 | -0.05 [-1.68, +1.58] |
| control_01 / CT / DISCIPLINE (anchor, n=5000) | 57.28 | 58.20 | 58.12 | 58.40 | 58.30 | 59.24 | 59.30 | 59.98 | 60.50 | +3.22 [+1.37, +5.07] |
| control_01 / T / DISCIPLINE (entry, n=5000) | 22.74 | 22.76 | 22.80 | 22.74 | 22.70 | 22.72 | 22.74 | 22.68 | 22.66 | -0.08 [-0.32, +0.16] |

Intervals are pointwise, not simultaneous across all curves. Different branches can desynchronize RNG draws; paired uncertainty is measured from actual seed outcomes. A nonsignificant endpoint is not proof of no mechanic, and adherence to a bad role assignment need not improve wins.

## G2: attribute effects

Counts below classify each fixture by whether its pointwise paired 95% endpoint interval excludes zero. These are fixture-specific observations, not simultaneous guarantees or universal skill rankings. Discipline includes the two additional role probes; other attributes have four map/side fixtures.

| Attribute | Positive endpoints | Negative endpoints | Unresolved endpoints |
|---|---:|---:|---:|
| AIM | 4 | 0 | 0 |
| RIFLING | 4 | 0 | 0 |
| AWPING | 3 | 0 | 1 |
| REACTION | 4 | 0 | 0 |
| GAME_SENSE | 4 | 0 | 0 |
| CONSISTENCY | 0 | 1 | 3 |
| COMMUNICATION | 2 | 1 | 1 |
| DISCIPLINE | 2 | 1 | 3 |

All eight measured attributes have a resolved effect in at least one fixture. Negative endpoints remain diagnostic findings; they do not justify deleting an attribute or reversing its mechanic. No attribute or coefficient is changed in this measurement pass.

The Consistency/utility follow-up is recorded separately; the historical H5 inversion is not assumed to recur in this rerun. Leadership is measured separately with active tactics; these eight-axis curves deliberately have no designated IGL. Negative Discipline effects can reflect adherence to a poor assignment. Composure awaits J.

## F7: bounded weight experiment

10 predeclared candidates, 500 training seeds starting at 4000000, then the best mean loss on 500 untouched seeds starting at 4100000. Loss averages squared residuals for KAST, survival, traded-death rate and multi-kill rate, scaled by max(cluster-CI half-width, 0.05). Opening time and all J-gated aggregates are excluded from selection. `weight-trials.json` retains every candidate and exact command.

| Candidate | Mean training loss |
|---|---:|
| baseline | 4.1477 |
| hold-belief-low | 4.5515 |
| hold-belief-medium | 4.4499 |
| hold-belief-high | 4.8138 |
| push-grouped | 4.1380 |
| trade-distance | 3.8005 |
| trade-belief-low | 3.6499 |
| fallback-health-low | 4.2465 |
| smoke-pressure-low | 3.9623 |
| smoke-pressure-high | 4.2354 |

## Independent confirmation and G3 comparisons

2,000 new seeds starting at 4200000 per map/arm, including the user-built Map1 as a third geometry. Reference: 96 loadout-filtered rounds from 12 Mirage match maps; 2,000 whole-map bootstrap resamples. MATCH uses target ± max(asymmetric bootstrap extent, 5 percentage points); opening-time tolerance is 5 seconds. These bands are provisional practical tolerances, not claims that a synthetic map should reproduce Mirage. J-gated rows are shown for diagnosis and cannot justify coefficient changes.

| Map | Candidate | Metric | Sim | Demo | Demo 95% CI | Verdict |
|---|---|---|---:|---:|---|---|
| arena_01 | baseline | KAST | 0.7794 | 0.7438 | [0.7158, 0.7732] | MATCH |
| arena_01 | baseline | Survival | 0.2660 | 0.3365 | [0.3050, 0.3678] | OUT |
| arena_01 | baseline | Traded deaths (5 s) | 0.4692 | 0.2182 | [0.1840, 0.2477] | OUT |
| arena_01 | baseline | 2+ kills / player-round | 0.1913 | 0.1615 | [0.1462, 0.1747] | MATCH |
| arena_01 | baseline | Opening mean (s) | 0.7469 | 40.4850 | [34.7059, 45.0658] | OUT |
| arena_01 | baseline | Gun ADR | 78.9421 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| arena_01 | baseline | Round duration (s) | 6.9939 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| arena_01 | baseline | Plant rate | 0.0550 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| arena_01 | baseline | CT win rate | 0.5485 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| control_01 | baseline | KAST | 0.7480 | 0.7438 | [0.7158, 0.7732] | MATCH |
| control_01 | baseline | Survival | 0.3098 | 0.3365 | [0.3050, 0.3678] | MATCH |
| control_01 | baseline | Traded deaths (5 s) | 0.3635 | 0.2182 | [0.1840, 0.2477] | OUT |
| control_01 | baseline | 2+ kills / player-round | 0.1729 | 0.1615 | [0.1462, 0.1747] | MATCH |
| control_01 | baseline | Opening mean (s) | 2.0112 | 40.4850 | [34.7059, 45.0658] | OUT |
| control_01 | baseline | Gun ADR | 76.4340 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| control_01 | baseline | Round duration (s) | 25.1702 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| control_01 | baseline | Plant rate | 0.2785 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| control_01 | baseline | CT win rate | 0.5745 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| data/maps/Map1.json | baseline | KAST | 0.6590 | 0.7438 | [0.7158, 0.7732] | OUT |
| data/maps/Map1.json | baseline | Survival | 0.3598 | 0.3365 | [0.3050, 0.3678] | MATCH |
| data/maps/Map1.json | baseline | Traded deaths (5 s) | 0.2117 | 0.2182 | [0.1840, 0.2477] | MATCH |
| data/maps/Map1.json | baseline | 2+ kills / player-round | 0.1757 | 0.1615 | [0.1462, 0.1747] | MATCH |
| data/maps/Map1.json | baseline | Opening mean (s) | 17.3048 | 40.4850 | [34.7059, 45.0658] | OUT |
| data/maps/Map1.json | baseline | Gun ADR | 66.4532 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| data/maps/Map1.json | baseline | Round duration (s) | 61.5943 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| data/maps/Map1.json | baseline | Plant rate | 0.7830 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| data/maps/Map1.json | baseline | CT win rate | 0.2260 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| arena_01 | trade-belief-low | KAST | 0.7721 | 0.7438 | [0.7158, 0.7732] | MATCH |
| arena_01 | trade-belief-low | Survival | 0.2687 | 0.3365 | [0.3050, 0.3678] | OUT |
| arena_01 | trade-belief-low | Traded deaths (5 s) | 0.4582 | 0.2182 | [0.1840, 0.2477] | OUT |
| arena_01 | trade-belief-low | 2+ kills / player-round | 0.1880 | 0.1615 | [0.1462, 0.1747] | MATCH |
| arena_01 | trade-belief-low | Opening mean (s) | 0.7469 | 40.4850 | [34.7059, 45.0658] | OUT |
| arena_01 | trade-belief-low | Gun ADR | 78.8179 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| arena_01 | trade-belief-low | Round duration (s) | 5.9230 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| arena_01 | trade-belief-low | Plant rate | 0.0330 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| arena_01 | trade-belief-low | CT win rate | 0.6130 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| control_01 | trade-belief-low | KAST | 0.7541 | 0.7438 | [0.7158, 0.7732] | MATCH |
| control_01 | trade-belief-low | Survival | 0.3063 | 0.3365 | [0.3050, 0.3678] | MATCH |
| control_01 | trade-belief-low | Traded deaths (5 s) | 0.3674 | 0.2182 | [0.1840, 0.2477] | OUT |
| control_01 | trade-belief-low | 2+ kills / player-round | 0.1746 | 0.1615 | [0.1462, 0.1747] | MATCH |
| control_01 | trade-belief-low | Opening mean (s) | 2.0112 | 40.4850 | [34.7059, 45.0658] | OUT |
| control_01 | trade-belief-low | Gun ADR | 76.6684 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| control_01 | trade-belief-low | Round duration (s) | 28.1426 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| control_01 | trade-belief-low | Plant rate | 0.2700 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| control_01 | trade-belief-low | CT win rate | 0.6010 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | KAST | 0.6630 | 0.7438 | [0.7158, 0.7732] | OUT |
| data/maps/Map1.json | trade-belief-low | Survival | 0.3733 | 0.3365 | [0.3050, 0.3678] | MATCH |
| data/maps/Map1.json | trade-belief-low | Traded deaths (5 s) | 0.2150 | 0.2182 | [0.1840, 0.2477] | MATCH |
| data/maps/Map1.json | trade-belief-low | 2+ kills / player-round | 0.1735 | 0.1615 | [0.1462, 0.1747] | MATCH |
| data/maps/Map1.json | trade-belief-low | Opening mean (s) | 17.3048 | 40.4850 | [34.7059, 45.0658] | OUT |
| data/maps/Map1.json | trade-belief-low | Gun ADR | 64.9447 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | Round duration (s) | 62.5211 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | Plant rate | 0.7860 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | CT win rate | 0.2235 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |

## Weight decision

Retain the existing weights: the candidate does not pass the independent confirmation rule.

Seed-paired delta-method 95% CI on loss difference, conditional on the fixed reference sample; not a simultaneous interval or a bootstrap of the fitted selection process.

Require a resolved improvement on all three confirmation geometries; otherwise retain baseline weights. Held-out directional validation must also pass.

| Map | Loss change (candidate − baseline) | Paired 95% CI |
|---|---:|---|
| arena_01 | -0.6487 | [-1.3075, +0.0101] |
| control_01 | +0.1489 | [-0.0799, +0.3776] |
| data/maps/Map1.json | +0.0051 | [-0.0495, +0.0598] |

## Reference eligibility and remaining limits

Regulation excluding rounds 1/13; all ten at freeze end have armor > 0 and rifle/sniper inventory; exact states only. Loadout-based full-buy proxy includes saved equipment and light sniper/rifle buys; no spending-intent label is inferred.

The source manifest is `data/reference/cologne-mirage-v2/manifest.json`; v1 is not added again. Multipart scores/round counters/Steam IDs are audited. `reference.json` records accepted round IDs, exclusions, archive/neutral hashes, 2/3-second trade sensitivity and reversed-same-tick-order sensitivity. Raw archives stay under generated/reference/.

No missed-shot target, role intention, communication quality or player attribute is inferred from demo state. Level-A combat fitting remains unavailable under the existing contract: flash/recoil/penetration, target assignment and health-capping need controlled extraction. Head-hit observations already parked at Q are not promoted. Combat coefficients, the fixed aim movement ladder and the professional attribute anchor remain unchanged.

These controls use fixed inventory and deliberately disable tactical calls; active IGL results are separate. Molotov AI, hazard-aware routes, armor/economy/full matches, walking/stealth and official-map geometry remain separate capabilities. The exposed gaps require follow-up calibration; this report does not certify full professional realism.
