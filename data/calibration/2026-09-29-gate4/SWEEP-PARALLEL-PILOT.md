# Excluded across-match scheduler pilot

Two simultaneous independent match owners reproduce all three original control
signatures for Map1 seed 4204100000 (29 rounds) and active BO3 seed 4204200000
(36 rounds). Both receive the unchanged live/replay check and independent neutral
verification, equipment validation and metric join. These reused control seeds
are excluded from sweep estimation. The exact records, original runtime freeze,
scheduler identity and complete campaign identity are retained in
[the machine report](SWEEP-PARALLEL-PILOT.json.txt).

The scheduler changes only orchestration across independent arms. It retains all
792 arms and 366,300 complete units, original helper, seeds, immutable content,
jar identities, per-match serial execution, independent checks and disk floor.
A failure cancels queued work; active owners finish and verify their current unit
before stopping. Resume rechecks retained records and reconciles complete orphans.
The serial owner must be drained and terminated before handoff: its unchanged
runner does not honor the parallel scheduler's exclusive owner lock.

Two scheduling tests passed and independent review found no blocking findings.
This validates concurrency compatibility, not population completion or acceptance.
