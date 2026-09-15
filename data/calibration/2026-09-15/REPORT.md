# F7 / G calibration evidence — 2026-09-15

Independent rounds, not full matches. These measurements use eight implemented attributes; Composure awaits J.

## G1: complete win-rate curves

All five A players vary one attribute; all other attributes and B stay at 80. Same 2,000 seeds (42–2041) at every point. AWPING uses AWP; other curves use AK-47. Discipline uses identical Support roles and conflicting dispositions on both teams. Other curves have neutral dispositions and no assigned roles. Values below are A round-win percentages; pointwise Wilson intervals and setup hashes are in `curves.csv`.

| Map / side / attribute | 50 | 55 | 60 | 65 | 70 | 75 | 80 | 85 | 90 | Δ90−50 pp [paired 95% CI] |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| arena_01 / T / AIM | 42.25 | 43.85 | 48.30 | 53.50 | 59.05 | 65.50 | 69.25 | 74.70 | 79.70 | +37.45 [+34.76, +40.14] |
| arena_01 / T / RIFLING | 59.00 | 60.65 | 64.00 | 65.55 | 66.95 | 67.40 | 69.25 | 70.35 | 72.65 | +13.65 [+10.97, +16.33] |
| arena_01 / T / AWPING | 71.80 | 73.85 | 75.25 | 77.60 | 78.25 | 79.35 | 80.25 | 81.05 | 82.80 | +11.00 [+8.84, +13.16] |
| arena_01 / T / REACTION | 60.40 | 61.75 | 63.05 | 65.00 | 66.90 | 68.30 | 69.25 | 70.55 | 72.30 | +11.90 [+9.44, +14.36] |
| arena_01 / T / GAME_SENSE | 49.80 | 53.80 | 56.35 | 60.00 | 65.45 | 66.40 | 69.25 | 73.35 | 76.20 | +26.40 [+23.62, +29.18] |
| arena_01 / T / CONSISTENCY | 65.90 | 65.05 | 66.80 | 67.70 | 67.65 | 68.65 | 69.25 | 69.90 | 69.60 | +3.70 [+1.01, +6.39] |
| arena_01 / T / COMMUNICATION | 66.75 | 65.95 | 66.20 | 67.80 | 67.25 | 68.00 | 69.25 | 70.20 | 70.75 | +4.00 [+1.77, +6.23] |
| arena_01 / T / DISCIPLINE | 61.95 | 61.90 | 61.40 | 61.30 | 61.25 | 61.40 | 61.60 | 61.75 | 61.60 | -0.35 [-1.21, +0.51] |
| arena_01 / CT / AIM | 11.05 | 13.10 | 15.45 | 18.80 | 22.55 | 26.45 | 30.60 | 35.80 | 40.85 | +29.80 [+27.48, +32.12] |
| arena_01 / CT / RIFLING | 22.55 | 22.80 | 24.35 | 26.25 | 27.40 | 29.25 | 30.60 | 31.75 | 34.00 | +11.45 [+9.39, +13.51] |
| arena_01 / CT / AWPING | 13.90 | 15.15 | 16.50 | 17.50 | 18.75 | 20.70 | 21.85 | 23.50 | 25.15 | +11.25 [+9.53, +12.97] |
| arena_01 / CT / REACTION | 24.60 | 25.25 | 25.40 | 26.75 | 28.00 | 29.80 | 30.60 | 30.95 | 32.80 | +8.20 [+6.29, +10.11] |
| arena_01 / CT / GAME_SENSE | 13.50 | 16.05 | 18.55 | 20.40 | 23.75 | 27.05 | 30.60 | 34.75 | 37.95 | +24.45 [+22.14, +26.76] |
| arena_01 / CT / CONSISTENCY | 26.50 | 27.40 | 27.75 | 29.65 | 30.15 | 30.00 | 30.60 | 30.70 | 31.10 | +4.60 [+2.12, +7.08] |
| arena_01 / CT / COMMUNICATION | 25.95 | 26.40 | 27.25 | 27.80 | 28.10 | 28.95 | 30.60 | 31.25 | 32.85 | +6.90 [+4.85, +8.95] |
| arena_01 / CT / DISCIPLINE | 39.55 | 39.45 | 39.50 | 38.75 | 39.15 | 39.15 | 38.75 | 39.05 | 38.95 | -0.60 [-2.20, +1.00] |
| control_01 / T / AIM | 37.95 | 39.20 | 40.15 | 43.05 | 45.15 | 47.50 | 51.50 | 55.45 | 59.40 | +21.45 [+19.03, +23.87] |
| control_01 / T / RIFLING | 44.85 | 45.90 | 46.80 | 47.30 | 48.40 | 48.60 | 51.50 | 52.65 | 54.30 | +9.45 [+7.36, +11.54] |
| control_01 / T / AWPING | 48.60 | 49.55 | 50.30 | 51.25 | 52.55 | 53.65 | 55.30 | 57.05 | 58.00 | +9.40 [+7.52, +11.28] |
| control_01 / T / REACTION | 46.85 | 48.20 | 48.40 | 48.80 | 48.85 | 49.45 | 51.50 | 52.55 | 53.10 | +6.25 [+4.34, +8.16] |
| control_01 / T / GAME_SENSE | 39.15 | 40.45 | 43.55 | 45.35 | 47.75 | 48.15 | 51.50 | 55.10 | 57.00 | +17.85 [+15.53, +20.17] |
| control_01 / T / CONSISTENCY | 51.05 | 50.65 | 50.85 | 51.40 | 51.45 | 50.85 | 51.50 | 51.40 | 51.60 | +0.55 [-1.53, +2.63] |
| control_01 / T / COMMUNICATION | 51.40 | 52.50 | 51.75 | 52.40 | 52.25 | 51.15 | 51.50 | 51.60 | 52.10 | +0.70 [-1.15, +2.55] |
| control_01 / T / DISCIPLINE | 49.40 | 48.10 | 47.40 | 46.90 | 46.75 | 46.55 | 45.85 | 46.10 | 46.05 | -3.35 [-5.20, -1.50] |
| control_01 / CT / AIM | 32.90 | 34.05 | 37.95 | 40.30 | 42.25 | 45.00 | 50.35 | 54.55 | 58.15 | +25.25 [+22.83, +27.67] |
| control_01 / CT / RIFLING | 41.90 | 43.20 | 44.25 | 45.00 | 46.10 | 47.70 | 50.35 | 51.65 | 52.75 | +10.85 [+8.74, +12.96] |
| control_01 / CT / AWPING | 39.70 | 40.75 | 42.10 | 43.05 | 44.35 | 45.00 | 47.30 | 48.25 | 49.25 | +9.55 [+7.68, +11.42] |
| control_01 / CT / REACTION | 44.15 | 44.95 | 46.35 | 47.00 | 47.95 | 49.05 | 50.35 | 50.90 | 52.00 | +7.85 [+5.92, +9.78] |
| control_01 / CT / GAME_SENSE | 34.75 | 36.75 | 38.80 | 42.15 | 42.65 | 45.75 | 50.35 | 53.95 | 57.05 | +22.30 [+19.92, +24.68] |
| control_01 / CT / CONSISTENCY | 47.55 | 47.80 | 48.40 | 49.00 | 50.45 | 50.75 | 50.35 | 50.20 | 50.20 | +2.65 [+0.51, +4.79] |
| control_01 / CT / COMMUNICATION | 50.85 | 49.85 | 50.85 | 51.25 | 50.45 | 50.75 | 50.35 | 50.10 | 50.60 | -0.25 [-2.17, +1.67] |
| control_01 / CT / DISCIPLINE | 53.05 | 53.30 | 53.30 | 53.10 | 53.20 | 53.10 | 53.30 | 52.80 | 53.25 | +0.20 [-0.98, +1.38] |
| control_01 / CT / DISCIPLINE (anchor, n=5000) | 59.86 | 59.84 | 60.14 | 60.72 | 60.68 | 59.82 | 59.38 | 58.68 | 58.68 | -1.18 [-3.01, +0.65] |
| control_01 / T / DISCIPLINE (entry, n=5000) | 52.48 | 52.46 | 52.40 | 52.34 | 52.22 | 52.12 | 51.80 | 51.66 | 51.64 | -0.84 [-1.10, -0.58] |

Intervals are pointwise, not simultaneous across all curves. Different branches can desynchronize RNG draws; paired uncertainty is measured from actual seed outcomes. A nonsignificant endpoint is not proof of no mechanic, and adherence to a bad role assignment need not improve wins.

## F7: bounded weight experiment

Eight predeclared candidates, 500 training seeds (42–541), then the best mean loss on 500 untouched seeds (100042–100541). Loss averages squared residuals for KAST, survival, traded-death rate and multi-kill rate, scaled by max(cluster-CI half-width, 0.05). Opening time and all J-gated aggregates are excluded from selection. `weight-trials.json` retains every candidate and exact command.

| Candidate | Mean training loss |
|---|---:|
| baseline | 8.0387 |
| hold-belief-low | 7.8012 |
| hold-belief-medium | 7.5352 |
| hold-belief-high | 8.0467 |
| push-grouped | 7.8971 |
| trade-distance | 7.2918 |
| trade-belief-low | 7.1520 |
| fallback-health-low | 8.1596 |

## Independent confirmation and G3 comparisons

2,000 new seeds (200042–202041) per map/arm, including the user-built Map1 as a third geometry. Reference: 96 loadout-filtered rounds from 12 Mirage match maps; 2,000 whole-map bootstrap resamples. MATCH uses target ± max(asymmetric bootstrap extent, 5 percentage points); opening-time tolerance is 5 seconds. These bands are provisional practical tolerances, not claims that a synthetic map should reproduce Mirage. J-gated rows are shown for diagnosis and cannot justify coefficient changes.

| Map | Candidate | Metric | Sim | Demo | Demo 95% CI | Verdict |
|---|---|---|---:|---:|---|---|
| arena_01 | baseline | KAST | 0.8511 | 0.7438 | [0.7158, 0.7732] | OUT |
| arena_01 | baseline | Survival | 0.2424 | 0.3365 | [0.3050, 0.3678] | OUT |
| arena_01 | baseline | Traded deaths (5 s) | 0.5625 | 0.2182 | [0.1840, 0.2477] | OUT |
| arena_01 | baseline | 2+ kills / player-round | 0.1849 | 0.1615 | [0.1462, 0.1747] | MATCH |
| arena_01 | baseline | Opening mean (s) | 0.6705 | 40.4850 | [34.7059, 45.0658] | OUT |
| arena_01 | baseline | Gun ADR | 81.6490 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| arena_01 | baseline | Round duration (s) | 5.1101 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| arena_01 | baseline | Plant rate | 0.0230 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| arena_01 | baseline | CT win rate | 0.3045 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| control_01 | baseline | KAST | 0.7817 | 0.7438 | [0.7158, 0.7732] | MATCH |
| control_01 | baseline | Survival | 0.3040 | 0.3365 | [0.3050, 0.3678] | MATCH |
| control_01 | baseline | Traded deaths (5 s) | 0.3761 | 0.2182 | [0.1840, 0.2477] | OUT |
| control_01 | baseline | 2+ kills / player-round | 0.1771 | 0.1615 | [0.1462, 0.1747] | MATCH |
| control_01 | baseline | Opening mean (s) | 2.0004 | 40.4850 | [34.7059, 45.0658] | OUT |
| control_01 | baseline | Gun ADR | 77.0481 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| control_01 | baseline | Round duration (s) | 44.6247 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| control_01 | baseline | Plant rate | 0.3680 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| control_01 | baseline | CT win rate | 0.4520 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| data/maps/Map1.json | baseline | KAST | 0.7020 | 0.7438 | [0.7158, 0.7732] | MATCH |
| data/maps/Map1.json | baseline | Survival | 0.4039 | 0.3365 | [0.3050, 0.3678] | OUT |
| data/maps/Map1.json | baseline | Traded deaths (5 s) | 0.2616 | 0.2182 | [0.1840, 0.2477] | MATCH |
| data/maps/Map1.json | baseline | 2+ kills / player-round | 0.1585 | 0.1615 | [0.1462, 0.1747] | MATCH |
| data/maps/Map1.json | baseline | Opening mean (s) | 17.3382 | 40.4850 | [34.7059, 45.0658] | OUT |
| data/maps/Map1.json | baseline | Gun ADR | 63.5664 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| data/maps/Map1.json | baseline | Round duration (s) | 57.4954 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| data/maps/Map1.json | baseline | Plant rate | 0.8570 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| data/maps/Map1.json | baseline | CT win rate | 0.0525 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| arena_01 | trade-belief-low | KAST | 0.8458 | 0.7438 | [0.7158, 0.7732] | OUT |
| arena_01 | trade-belief-low | Survival | 0.2417 | 0.3365 | [0.3050, 0.3678] | OUT |
| arena_01 | trade-belief-low | Traded deaths (5 s) | 0.5596 | 0.2182 | [0.1840, 0.2477] | OUT |
| arena_01 | trade-belief-low | 2+ kills / player-round | 0.1832 | 0.1615 | [0.1462, 0.1747] | MATCH |
| arena_01 | trade-belief-low | Opening mean (s) | 0.6705 | 40.4850 | [34.7059, 45.0658] | OUT |
| arena_01 | trade-belief-low | Gun ADR | 81.4138 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| arena_01 | trade-belief-low | Round duration (s) | 5.0813 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| arena_01 | trade-belief-low | Plant rate | 0.0215 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| arena_01 | trade-belief-low | CT win rate | 0.3190 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| control_01 | trade-belief-low | KAST | 0.7836 | 0.7438 | [0.7158, 0.7732] | MATCH |
| control_01 | trade-belief-low | Survival | 0.3049 | 0.3365 | [0.3050, 0.3678] | MATCH |
| control_01 | trade-belief-low | Traded deaths (5 s) | 0.3671 | 0.2182 | [0.1840, 0.2477] | OUT |
| control_01 | trade-belief-low | 2+ kills / player-round | 0.1741 | 0.1615 | [0.1462, 0.1747] | MATCH |
| control_01 | trade-belief-low | Opening mean (s) | 2.0004 | 40.4850 | [34.7059, 45.0658] | OUT |
| control_01 | trade-belief-low | Gun ADR | 77.2613 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| control_01 | trade-belief-low | Round duration (s) | 46.5462 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| control_01 | trade-belief-low | Plant rate | 0.3580 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| control_01 | trade-belief-low | CT win rate | 0.4695 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | KAST | 0.7036 | 0.7438 | [0.7158, 0.7732] | MATCH |
| data/maps/Map1.json | trade-belief-low | Survival | 0.4213 | 0.3365 | [0.3050, 0.3678] | OUT |
| data/maps/Map1.json | trade-belief-low | Traded deaths (5 s) | 0.2591 | 0.2182 | [0.1840, 0.2477] | MATCH |
| data/maps/Map1.json | trade-belief-low | 2+ kills / player-round | 0.1514 | 0.1615 | [0.1462, 0.1747] | MATCH |
| data/maps/Map1.json | trade-belief-low | Opening mean (s) | 17.3382 | 40.4850 | [34.7059, 45.0658] | OUT |
| data/maps/Map1.json | trade-belief-low | Gun ADR | 61.8400 | 67.7438 | [65.0659, 70.6969] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | Round duration (s) | 57.8348 | 94.5111 | [89.8219, 98.7386] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | Plant rate | 0.8665 | 0.4583 | [0.3563, 0.5604] | N/A (gated: J) |
| data/maps/Map1.json | trade-belief-low | CT win rate | 0.0470 | 0.5729 | [0.4800, 0.6598] | N/A (gated: J) |

## Weight decision

Retain the existing weights: the candidate does not pass the independent confirmation rule.

Seed-paired delta-method 95% CI on loss difference, conditional on the fixed reference sample; not a simultaneous interval or a bootstrap of the fitted selection process.

Require a resolved improvement on all three confirmation geometries; otherwise retain baseline weights.

| Map | Loss change (candidate − baseline) | Paired 95% CI |
|---|---:|---|
| arena_01 | -0.3016 | [-1.0972, +0.4940] |
| control_01 | -0.2749 | [-0.5272, -0.0226] |
| data/maps/Map1.json | +0.2396 | [+0.1771, +0.3021] |

## Reference eligibility and remaining limits

Regulation excluding rounds 1/13; all ten at freeze end have armor > 0 and rifle/sniper inventory; exact states only. Loadout-based full-buy proxy includes saved equipment and light sniper/rifle buys; no spending-intent label is inferred.

The source manifest is `data/reference/cologne-mirage-v2/manifest.json`; v1 is not added again. Multipart scores/round counters/Steam IDs are audited. `reference.json` records accepted round IDs, exclusions, archive/neutral hashes, 2/3-second trade sensitivity and reversed-same-tick-order sensitivity. Raw archives stay under generated/reference/.

No missed-shot target, role intention, communication quality or player attribute is inferred from demo state. Level-A combat fitting remains unavailable under the existing contract: flash/recoil/penetration, target assignment and health-capping need controlled extraction. Head-hit observations already parked at Q are not promoted. Combat coefficients, the fixed aim movement ladder and the professional attribute anchor remain unchanged.

Utility, armor/economy/full matches, tactical calls, walking/stealth and official-map geometry remain separate capabilities. The exposed gaps must be revisited after H/J; this report does not certify full professional realism.
