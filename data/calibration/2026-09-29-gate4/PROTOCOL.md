# Gate 4 active-pool pipeline pilot protocol — declared 2026-09-29

This is the first task in the [Gate 4 plan](../../../docs/superpowers/plans/2026-09-29-gate4-behavioral-acceptance.md).
It checks whether the existing full-match runner can freeze the **active**
Map1–Map7 pool and reconcile independent raw events. It cannot select weights,
establish behavioral plausibility or count as held-out confirmation.

## Frozen design before outcomes

- Pool: `data/match-pools/active-v1.json`, BO3, current roster/rules/buy policy
  and templated tactics. Do not edit the seven maps or generated spatial atlases.
- Three independent series, seeds **4204000000–4204000002**. The wrapper uses
  one-tick replay and a two-worker across-series parallel run for each seed;
  Python independently reduces each serial raw event stream.
- Freeze the installed engine/batch jars, Java version, current source SHA-256
  and all repository `data/**/*.json` bytes in the manifest. The wrapper checks
  jar and JSON content again after the cohort. Keep the generated raw files under
  `generated/gate4-pilot-4204000000/`; commit only the compact report here.
- Pilot pass: three complete series, zero aborts, serial/replay/parallel
  signatures identical, and Python/Java round, score, statistics and economy
  reconciliation for every series. A failure stays visible and is investigated
  before any acceptance campaign. No observed win, plant or defuse count can
  change the sample or justify a gameplay parameter change.

Run from the repository root after `./gradlew :batch:installDist`:

```sh
python3 -m tools.refstats.run_match_acceptance generated/gate4-pilot-4204000000 --count 3 --seed 4204000000 --pool data/match-pools/active-v1.json
```

The later campaign starts only after a separate pre-outcome precision review.
The default proposed budgets are 500 independent BO1s per map/policy arm,
200 BO3s for lifecycle and 1,000 paired matches per pressure comparison.
Round/player observations within a series are dependent. The 40-demo Mirage
cohort is only a capability-filtered external descriptor; custom-map outcomes
must not be presented as a same-map fit.
