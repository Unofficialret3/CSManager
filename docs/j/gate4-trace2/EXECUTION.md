# Frozen trace-2 diagnostic execution

The [comparison card](campaign.json), isolated one-class mechanism and
[four excluded pilot units](../../../data/calibration/2026-09-29-gate4/TRACE2-PILOT.md)
were committed as `307b317` before fresh execution. Accepted runtime remains
unchanged; isolated ablation is `f5943f5` in
`/private/tmp/csmanager-gate4-trace2`.

Two across-match variant owners execute Map1 then Map6. Each invokes the unchanged
`tools.refstats.run_match_acceptance` with the declared pool, seed, count and forced
map. All producer source fingerprints are checked against the corresponding pilot
before launch. Raw units live under `generated/gate4-trace2/{baseline,ablation}`.
Logs are `generated/gate4-trace2-{baseline,ablation}.log`. Each cohort retains
serial, parallel, one-tick replay and independent reconciliation.

The queued reducer waits for all four independent-verification artifacts, then
requires every declared unit and exact source/runtime/content identities:

```sh
python3 docs/j/gate4-trace2/report-trace2.py \
  docs/j/gate4-trace2/campaign.json \
  generated/gate4-trace2/baseline generated/gate4-trace2/ablation \
  generated/gate4-trace2/report.json \
  --mechanism data/calibration/2026-09-29-gate4/TRACE2-MECHANISM.json.txt
```

Its log is `generated/gate4-trace2-reduction.log`. Existing output is never
overwritten. If a producer fails, retain its evidence and inspect the failure;
completion markers are not an acceptance result. Reconcile and retain the full
report before interpreting survival sensitivity. The seven diagnosed integration
fixture failures remain explicit; this ablation cannot be merged or promoted.
