# Complete fixed-importance capture

The reviewed [card](campaign.json) is six arms over 1,000 paired complete BO1
seeds across all seven maps: 6,000 executions. Before launch, retain and commit
[mechanism and twelve excluded pilot contexts](../../../data/calibration/2026-09-29-gate4/PRESSURE-PILOT.md).
Independent review reverified all 24 raw pilot executions and exact numeric
pressure policies; no remaining findings. Both diagnostics remain unmerged.

```sh
python3 docs/j/gate4-pressure/capture.py \
  docs/j/gate4-pressure/campaign.json \
  data/calibration/2026-09-29-gate4/PRESSURE-MECHANISM.json.txt \
  generated/gate4-pressure-pilot-final generated/gate4-pressure \
  > generated/gate4-pressure-capture.log 2>&1
```

The runner revalidates pilots before creation, snapshots mode runtimes/helper,
freezes its source, complete card and mechanism, and independently verifies every
live/replay unit before writing its record. Owners run LOW/HIGH across separate
matches; no concurrency occurs within a match. Source/content/runtime guards run
before and after each new unit. The canonical replay must identify the correct
numeric clamp. Resume rechecks records; complete orphans reconcile, partial
artifacts fail closed and remain for audit. Below 15 GiB free, creation stops.

`generated/gate4-pressure/owner.lock` identifies the exclusive campaign owner.
Do not remove it while an owner remains active; the existing attribute sweep has
its own directory/owner and remains independent. A failure signals the other mode
to finish and verify its current unit, then stop. Card, mechanism, pipeline,
producer, production sources and pinned reducers must remain unchanged while
capture runs. New independent report helpers can be added without editing these
frozen sources. Preserve every adverse/no-effect record and the full sample budget.

Complete capture does not close pressure acceptance. A complete six-arm paired
reducer must recheck all raw records, resample each seed vector together, retain
all map/side cells and independently separate Composure from Consistency before
interpreting differences. No partial curve or selected favorable context replaces
that full report. Diagnostic public importance is controlled; total living-count
pressure remains endogenous. Validation/held-out policy promotion is separate.
