# H5 utility and timing diagnostics

Raw event facts from the confirmation seeds. Each row includes 10 players per round. Flash exposures can overlap; exposure counts do not measure distinct flashes, assists or effective blind uptime.

| Map / arm | Flashes / round | Smoke / round | Enemy exposures / round | Friendly + self / round | Flash p50 / p90 (s) |
|---|---:|---:|---:|---:|---|
| arena_01 / baseline | 18.000 | 0.070 | 20.349 | 19.088 | 0.0 / 0.1 |
| control_01 / baseline | 18.311 | 0.053 | 19.864 | 18.316 | 0.1 / 0.1 |
| data/maps/Map1.json / baseline | 18.860 | 0.474 | 0.000 | 0.000 | 0.1 / 0.1 |
| arena_01 / smoke-pressure-low | 18.000 | 0.121 | 20.343 | 19.090 | 0.0 / 0.1 |
| control_01 / smoke-pressure-low | 18.996 | 4.727 | 19.291 | 18.135 | 0.1 / 0.1 |
| data/maps/Map1.json / smoke-pressure-low | 18.852 | 5.335 | 0.000 | 0.000 | 0.1 / 0.1 |

## Shared demo/simulation distributions

First enemy damage is an observable damage timestamp, not first sight or contact. Trade delays include only traded deaths within five seconds; rates use all deaths. Nearest-rank quantiles have explicit observation counts in `utility.json`. Timing remains geometry/tactics dependent and is excluded from weight selection.

| Source | Opening p10 / p50 / p90 (s) | Trade delay p10 / p50 / p90 (s) | Trade 2 / 3 / 5 s (%) |
|---|---|---|---|
| Demo | 14.156 / 35.750 / 74.875 | 0.422 / 1.516 / 4.281 | 13.66 / 16.80 / 21.82 |
| arena_01 / baseline | 0.900 / 1.000 / 1.100 | 0.200 / 1.100 / 3.100 | 19.28 / 24.32 / 27.39 |
| control_01 / baseline | 1.200 / 2.800 / 3.000 | 0.100 / 0.500 / 4.100 | 24.85 / 27.26 / 35.45 |
| data/maps/Map1.json / baseline | 15.800 / 16.400 / 18.900 | 0.100 / 0.400 / 2.100 | 20.83 / 22.65 / 23.51 |
| arena_01 / smoke-pressure-low | 0.900 / 1.000 / 1.100 | 0.200 / 1.100 / 3.100 | 19.12 / 24.22 / 27.35 |
| control_01 / smoke-pressure-low | 2.700 / 2.900 / 3.800 | 0.000 / 0.300 / 3.800 | 23.30 / 24.32 / 30.23 |
| data/maps/Map1.json / smoke-pressure-low | 15.800 / 16.500 / 18.900 | 0.100 / 0.400 / 2.100 | 21.39 / 23.38 / 24.25 |

## Scope and interpretation

Flash has one consideration: for every positive weight, exp(w × log(f) / w) = f. A positive flash-weight adjustment cannot fix throw timing. Smoke has two considerations, so its relative pressure/team-support weighting is tested. No grenade effect constants are fitted from aggregate win rate or unvalidated demo exposure estimates.

The inventory is fixed at one smoke and two flashes per player. Molotov has no AI caller; hazard-aware routing, H1b’s legacy Trade expectation, armor/economy, coordinated IGL calls and official-map geometry retain their own scope. Remaining realism gaps are not resolved by this measurement pass.

Replay check: 40,000 matching all-80 event hashes across 4 map/side scenarios.

## Exploratory Consistency diagnostic

Exploratory Arena T diagnostic, not a tuning candidate. Zero base score retains candidates and noise; it is not an inventory-off switch.

| Flash scoring | A wins at 50 | A wins at 90 | Change pp [paired 95% CI] |
|---|---:|---:|---|
| baseline | 182/500 | 120/500 | -12.40 [-17.21, -7.59] |
| zero-flash-score | 195/500 | 239/500 | +8.80 [+3.25, +14.35] |

Seeds 800042–800541 are separate from fitting/confirmation. All other skills are 80. The experiment changes the flash score on both teams; it tests the skill effect within each policy, not a policy advantage for one team. The default-policy inversion reverses under this ablation, supporting a utility-policy problem rather than justification to weaken the Consistency attribute. Throw counts and overlapping blind exposures are retained in `consistency-probe.json`. Do not promote this ablation: suppressing throws does not implement useful utility timing.
