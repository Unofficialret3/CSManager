# Observation-driven sequence learning

Paired adaptation 0.8 minus 0.0 across 100 independent sequence replicates per pattern; pointwise normal 95% intervals. Twelve rounds within a sequence are dependent.

The opponent is instructed to hit A for twelve rounds, or A for six and then B for six. The CT engine reads actual plant observations only, never this experimental label. Observed A/B counts below check whether the instructed pattern actually occurred.

| Pattern | Metric | Adaptation 0 | Adaptation 0.8 | Paired change [95% CI] |
|---|---|---:|---:|---:|
| stationary | late_a_choice | 0.4850 | 1.0000 | +0.5150 [+0.4852, +0.5448] |
| stationary | late_b_choice | 0.5150 | 0.0000 | -0.5150 [-0.5448, -0.4852] |
| stationary | final_a_estimate | 0.5000 | 1.0000 | +0.5000 [+0.5000, +0.5000] |
| stationary | observed_a | 12.0000 | 12.0000 | +0.0000 [+0.0000, +0.0000] |
| stationary | observed_b | 0.0000 | 0.0000 | +0.0000 [+0.0000, +0.0000] |
| switch | late_a_choice | 0.5083 | 0.1667 | -0.3417 [-0.3759, -0.3074] |
| switch | late_b_choice | 0.4917 | 0.8333 | +0.3417 [+0.3074, +0.3759] |
| switch | final_a_estimate | 0.5000 | 0.0001 | -0.4999 [-0.4999, -0.4999] |
| switch | observed_a | 6.0000 | 6.0000 | +0.0000 [+0.0000, +0.0000] |
| switch | observed_b | 6.0000 | 6.0000 | +0.0000 [+0.0000, +0.0000] |

This remains a fixed-loadout seed+i sequence experiment. It does not claim J match-owned RNG, clock, economy, halftime, or match replay. A selection change demonstrates feedback, not a universal win-rate benefit. No-observation rounds leave the read unchanged.
