# Utility and timing diagnostics

Raw event facts from the confirmation seeds. Each row includes 10 players per round. Flash exposures can overlap; exposure counts do not measure distinct flashes, assists or effective blind uptime.

| Map / arm | Flashes / round | Smoke / round | Enemy exposures / round | Friendly + self / round | Flash p50 / p90 (s) |
|---|---:|---:|---:|---:|---|
| arena_01 / baseline | 1.286 | 0.130 | 1.808 | 0.704 | 1.0 / 2.3 |
| control_01 / baseline | 0.943 | 0.042 | 0.794 | 0.257 | 2.4 / 6.6 |
| data/maps/Map1.json / baseline | 0.340 | 0.138 | 0.184 | 0.104 | 22.8 / 42.9 |
| arena_01 / trade-belief-low | 1.236 | 0.124 | 1.738 | 0.577 | 0.9 / 2.2 |
| control_01 / trade-belief-low | 0.953 | 0.043 | 0.777 | 0.291 | 2.4 / 6.8 |
| data/maps/Map1.json / trade-belief-low | 0.330 | 0.131 | 0.183 | 0.114 | 22.7 / 42.8 |

## Shared demo/simulation distributions

First enemy damage is an observable damage timestamp, not first sight or contact. Trade delays include only traded deaths within five seconds; rates use all deaths. Nearest-rank quantiles have explicit observation counts in `utility.json`. Timing remains geometry/tactics dependent and is excluded from weight selection.

| Source | Opening p10 / p50 / p90 (s) | Trade delay p10 / p50 / p90 (s) | Trade 2 / 3 / 5 s (%) |
|---|---|---|---|
| Demo | 14.156 / 35.750 / 74.875 | 0.422 / 1.516 / 4.281 | 13.66 / 16.80 / 21.82 |
| arena_01 / baseline | 0.700 / 0.700 / 1.000 | 0.200 / 1.200 / 3.000 | 35.37 / 42.48 / 46.92 |
| control_01 / baseline | 1.000 / 2.500 / 2.700 | 0.100 / 0.400 / 4.100 | 26.01 / 28.41 / 36.35 |
| data/maps/Map1.json / baseline | 15.600 / 16.400 / 18.700 | 0.100 / 0.400 / 2.100 | 18.71 / 20.20 / 21.17 |
| arena_01 / trade-belief-low | 0.700 / 0.700 / 1.000 | 0.100 / 1.200 / 2.900 | 36.45 / 42.00 / 45.82 |
| control_01 / trade-belief-low | 1.000 / 2.500 / 2.700 | 0.100 / 0.400 / 4.100 | 26.95 / 29.09 / 36.74 |
| data/maps/Map1.json / trade-belief-low | 15.600 / 16.400 / 18.700 | 0.100 / 0.400 / 2.100 | 19.00 / 20.47 / 21.50 |

## Scope and interpretation

Flash has one consideration: for every positive weight, exp(w × log(f) / w) = f. A positive flash-weight adjustment cannot fix throw timing. Smoke has two considerations, so its relative pressure/team-support weighting is tested. No grenade effect constants are fitted from aggregate win rate or unvalidated demo exposure estimates.

The inventory is fixed at one smoke and two flashes per player. Molotov has no AI caller; hazard-aware routing, H1b’s legacy Trade expectation, armor/economy and official-map geometry retain their own scope. Coordinated IGL calls are deliberately disabled in these controls and evaluated separately. Remaining realism gaps are not resolved by this measurement pass.

Replay check: 40,000 matching all-80 event hashes across 4 map/side scenarios.

## Exploratory Consistency diagnostic

Exploratory Arena T diagnostic, not a tuning candidate. Zero base score retains candidates and noise; it is not an inventory-off switch.

| Flash scoring | A wins at 50 | A wins at 90 | Change pp [paired 95% CI] |
|---|---:|---:|---|
| baseline | 190/500 | 203/500 | +2.60 [-3.01, +8.21] |
| zero-flash-score | 195/500 | 250/500 | +11.00 [+5.47, +16.53] |

Seeds 6001000–6001499 are separate from fitting/confirmation. All other skills are 80. The experiment changes the flash score on both teams; it tests the skill effect within each policy, not a policy advantage for one team. Interpret the current endpoint intervals above; an inversion in a historical run is not assumed to recur. Throw counts and overlapping blind exposures are retained in `consistency-probe.json`. Do not promote this ablation: suppressing throws does not implement useful utility timing.
