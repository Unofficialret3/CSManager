# Baseline viewer test failure

Cause: stale fixed hit seed in LiveRoundTest.nextSessionTendencyStartsFreshAndFoldsARealObservation, not a current nondeterminism or tendency-folding defect.

Gate-2 commit 10e056e adds dead-designated-IGL relay RNG consumption. Follow-up c4c2f4b explicitly retunes the same fixture in batch SequenceRunnerTest from seeds 31/104 to 122/178, documenting why. It touches three batch test files only; the equivalent viewer test still uses seed 31, with a historical comment incorrectly claiming seed 31 remains a real plant. LiveRoundTest was last modified before that RNG shift (796a748).

A direct package-local probe compiled against current existing build outputs, recreating the viewer's exact scenario (including roster name), confirms:

| seed | observed site | opportunities | estimate | lastUpdatedRound |
|---|---|---:|---:|---:|
|31|none|0|0.5|-1|
|41|none|0|0.5|-1|
|122|A_SITE|1|0.8|0|
|178|A_SITE|1|0.8|0|

Probe source: /tmp/SpatialSeedProbe.java, compiled to /tmp/csmanager-seed-probe. The run took ~0.28 seconds. No repository files were modified and no full tests/performance workloads were launched.

Minimal durable fix: update this one real-observation fixture to seed 122, update its assertion message, and replace obsolete seed-search comment with current engine revision/history explanation referencing the dead-IGL relay shift. Keep assertEquals(1, opportunities) and assertNotEquals(neutralPrior, estimate) unchanged. Prefer explicitly assert observed A_SITE from actual events as an additional fixture precondition if desired; never skip, soften, or assume this real observation. Seed 41 negative-control test remains valid unchanged. Run focused LiveRoundTest afterwards.

A fixed seed is deliberately version-sensitive because actual simulation policy is under test. Do not introduce an unbounded runtime seed search or mock the observation to make it permanently pass; future legitimate policy changes require reviewing and retuning the fixture with the same hard behavioral assertions.
