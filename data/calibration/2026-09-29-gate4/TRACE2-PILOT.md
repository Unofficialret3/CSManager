# Trace-2 diagnostic pilot — excluded from estimation

Four complete original-control pilot matches (baseline and isolated ablation,
Map1 and Map6) pass exact serial/parallel/one-tick replay checks, independent
full-match reconciliation, and zero-abort checks. Baseline signatures match the
original controls. The reducer independently reconciles terminal survival and
sampled lifetime; it freezes all refstats dependencies.

Report SHA-256: `3ebbc1051b522759dbb81b7fb2b53ecc34cea04e515c39e88e55bade27eb0504`.
[Machine report](TRACE2-PILOT.json.txt), [four frozen producer manifests, signatures
and independent checks](TRACE2-PILOT-INPUTS.json.gz),
[mechanism and runtime audit](TRACE2-MECHANISM.json.txt),
[complete test inventory](TRACE2-TEST-INVENTORY.jsonl.gz), and
[consumer probes](TRACE2-CONSUMER-PROBES.json.txt) retain exact evidence.

Only GeometryFacingPlanner.class changes; batch runtime and bundled JSON are
identical. The isolated ablation passes 1,175 of 1,182 Java tests. Seven failures
are retained: two intentionally removed route-preview assertions and five
plant-dependent consumer fixtures. Independent sequence/viewer probes confirm
that plant absence, rather than broken observation folding, explains those five
fixtures. This is deliberately **not production compatible** and will not be
merged or promoted. Nine Python reducer/runtime tests pass; independent review
found no remaining critical or important issues.

The preregistered fresh diagnostic is 500 paired BO1 matches each on Map1 and
Map6 (2,000 executions), complete-match pairing and 2,000 bootstrap samples.
Pilot effects are not used for acceptance, stopping, or tuning. Gate 4 remains open.
