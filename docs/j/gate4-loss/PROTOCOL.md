# Gate 4 post-loss buy-state analysis

This exploratory extension uses the existing untreated control: seven
500-match BO1 arms and 200 active BO3 series. The control outcomes were
already inspected; this is a descriptive analysis, with no candidate or
acceptance threshold selected from its results.

For each round after the first completed round of a map, identify the
previous loser by persistent team identity. Determine that team's current
side from the new round's lifecycle context, including halftime and OT
switches. Join its exact post-buy loadout and side-assigned purchase spend
to whether it wins the current round. Reset previous-winner state at each
new map. A new-map opening round has no recovery opportunity.

Report CT and T separately, using 0–1 versus 2–5 players who have positive
armor and a rifle/sniper-category primary immediately after buy. These are
team gear strata, not the earlier all-ten match-round strata. Retain exact
recovered/eligible counts, mean purchase spend, mean armored-rifle player
count, and pointwise 95% intervals from 2,000 resamples of complete matches
or BO3 series. Empty cells are null. Series with no observations in a cell
remain in the resampling population.

The reducer rechecks the frozen JSON content fingerprint, declared seeds,
complete arm counts, canonical event hashes and independent event/Java
statistics reconciliation. Missing side or loadout contexts, mismatched
recovery outcomes and orphan snapshots fail closed. No simulator behavior
changes. The post-loss equipment cells are observational: map geometry,
side, survivors, money, buy policy and pressure may all affect both gear
and recovery. They cannot establish a buy-policy treatment effect.

Run from the repository root:

```sh
python3 docs/j/gate4-loss/reduce.py data/calibration/2026-09-29-gate4/CONTROL.json generated/gate4-control generated/gate4-post-loss-report.json
```
