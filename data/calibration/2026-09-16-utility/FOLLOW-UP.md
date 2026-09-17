# What H5 exposes for the next utility pass

H5 measures the current H1–H4 implementation. Its weight decision is recorded in
`REPORT.md`; these behavior gaps require their own implementation and validation.

1. **Give flash a meaningful opportunity score.** `teamCommitment` only counts
   teammates in the current zone, so the grouped spawn is highly attractive. On
   the 500-seed Arena baseline, players spend 18 flashes per round at 0.0–0.1 s.
   There is no factor for whether anyone will benefit when the flash detonates.
   In the 2,000-round Map1 confirmation baseline, 37,719 flashes produce **zero**
   recorded blind exposures, and the 90th-percentile throw time is 0.1 s.
   A positive weight on this sole factor cancels mathematically. Evaluate expected
   usefulness and friendly exposure using map geometry, the player's beliefs and
   teammate intent; preserve the existing information boundaries. Do not introduce
   authored watch areas or inspect hidden enemy positions to score a throw.

2. **Validate the skill interaction when fixing that policy.** Consistency 50→90
   loses 12.4 pp on 500 fresh Arena T seeds with the current flash score, but gains
   8.8 pp with a zero flash base score on both teams. These are separate, paired
   effects within each policy. This exploratory result supports repairing the
   policy; it does not justify reversing the Consistency attribute or disabling
   utility in production. Keep this fixture as a future calibration comparison.

3. **Separate throw usefulness from target selection.** H4 selects a nearest-site
   target before scoring. Better timing alone cannot establish that the destination
   helps a teammate or blocks a useful sightline. Generate and score feasible
   candidates from geometry and available knowledge. Coordinate shared utility
   through future IGL intent when that contract exists; do not spend all inventory
   simply because several players share a zone. Remaining-inventory/overlap costs
   belong in the scored decision, not a hardcoded spawn timer.

4. **Keep grenade-effect fitting and fire integration explicit.** The current
   aggregates do not identify flash exposure curves, smoke radii or fire damage
   ramps. Those need controlled extraction with LOS, orientation, distance and
   overlapping-exposure handling. Before enabling Molotov AI, integrate `FireDamage`
   and `FireKill` into both Java statistics and neutral export, including friendly
   damage/death cases, then extend the shared golden test. Hazard-aware routing and
   H1b's legacy Trade expectation remain their existing roadmap items.

5. **Rerun the same protocol after behavior changes.** Use fresh confirmation seeds
   if any decision is informed by this report. Keep opening/contact distributions
   separate from the loss: the 200-round Map1 audit still opens at 17.36 s on average,
   whereas the eligible demo sample opens at 40.49 s. Map/tactical tempo, armor and
   the future economy/IGL layers remain confounders. Matching five-second trades
   alone does not close that gap: Map1's median traded-death delay is 0.400 s versus
   1.516 s in the eligible demos, despite its similar five-second traded-death rate.

The zero-score ablation retains decision candidates and noise and occasionally
still throws a flash. `utility.csv` counts overlapping exposures, not flash assists
or effective blind uptime. These limits apply to every conclusion above.
