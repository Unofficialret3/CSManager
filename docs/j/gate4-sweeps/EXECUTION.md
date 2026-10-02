# Full post-J attribute campaign execution

The [immutable campaign](campaign.json) contains 792 arms and 366,300 complete
matches/BO3 series: eleven axes × nine values × (7 × 500 BO1 + 200 BO3).
Its 50–90 steps and seed blocks implement the existing [protocol](PROTOCOL.md).
Four tests check complete budgets, within-curve pairing, disjoint blocks, exact
compatibility runtime identity and malformed inventory rejection. Independent
review found no remaining issues after executable-pilot binding and equipment
validation were added.

Run `python3 docs/j/gate4-sweeps/run-campaign.py docs/j/gate4-sweeps/campaign.json generated/gate4-sweep-campaign`.
The runner first snapshots the exact jars that passed the retained value-50
compatibility pilots, compiles the unchanged helper, and freezes Java, helper,
analysis, all production Java, full manifest and content fingerprints. It uses
one live-plus-replay series at a time while the separately frozen C2 comparison
runs. Composure curves run first, then the remaining full queue. This ordering
is declared before population outputs and does not alter budgets.

Every unit receives independent event/statistics reconciliation, exact canonical
replay/seed checks and post-buy schema/round/player validation before its verified
record is written. Resume verifies retained records; a complete orphan is verified,
while partial evidence is retained and fails closed for audit. Less than 15 GiB
free stops further creation without deleting evidence or reducing sample budgets.
Raw signatures, loadouts, events and replay remain available for every unit.

The four pipeline pilot timings were 11.32–23.03 seconds per live/replay unit
under concurrent capture load. Multiplying those timings by the full budget gives
approximately 48–98 serial days, before independent reduction; this is a rough
loaded-machine estimate, not a completion promise. The campaign is therefore
resumable. Across-match concurrency can be added after deterministic verification;
no parallel work occurs within a match. Neither a running campaign nor pipeline
validation closes Gate 4. Paired population reduction, adverse-cell investigation,
controlled pressure, active roles/IGL, useful utility and held-out policy acceptance
remain necessary.

## Across-match execution update (2026-10-02)

The [parallel scheduling pilot](../../../data/calibration/2026-09-29-gate4/SWEEP-PARALLEL-PILOT.md)
reproduces the exact original Map1/BO3 signatures concurrently. The new
`parallel_campaign.py` imports the unchanged frozen unit runner/checks; it never
changes the campaign inventory or any match implementation. Independent review
found no blocking issues. Four owners operate across distinct arms, each match
remaining serial. Queue ordering remains Composure first.

Before handoff, pause only the Python serial owner while it awaits its current
Java child, allow that child's live/replay/export to finish, then terminate the
Python owner. Independently reconcile its complete orphan and all retained records;
never kill a partial Java match. The parallel owner then resumes the same output
with a separately frozen scheduler identity and exclusive owner lock. The old
serial runner must stay terminated because it does not honor that lock.

Run `python3 docs/j/gate4-sweeps/parallel_campaign.py docs/j/gate4-sweeps/campaign.json generated/gate4-sweep-campaign --workers 4`.
On failure, cancel pending arms and let current units finish and verify before
exit. A stale lock is retained for audit after an ungraceful process death; do not
remove it while an owner remains alive. No population budget has been reduced.
Across-match concurrency improves throughput but does not establish a completion
date or replace the required complete-population and paired-outcome reduction.
