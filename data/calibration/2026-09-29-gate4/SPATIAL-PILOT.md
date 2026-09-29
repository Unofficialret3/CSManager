# Gate 4 spatial observer pilot

The read-only observer was run on active-pool seed `4204000000`, the first
predeclared pipeline-pilot series. Its event hash was
`3b0982a299ce7c71b85c23b40f116c6005e52eb6082fbfb0d6544b1fa4e4e876`,
identical to the frozen [pilot signature](PILOT.md). A separate fixed-seed
Java regression compares events, statistics and replay with observation off.
The sidecar is retained locally at
`generated/gate4-pilot-4204000000/cohort/series-0001/spatial-v3.jsonl.gz`
(compressed SHA-256
`777dde08fc06945d8e44d9a20b04abf951f801d8b71b70a9662d5f96b2b749e5`).

This exploratory pilot contains 38 round headers and 232,950 player-tick rows.
The highest cached route-plan query count was two, below the shared four-query
budget. Deduplication yielded 1,854 route-plan cost comparisons. The
predeclared post-plant movement heuristic classified 22 rounds as approached,
five as no approach, one as death without proven approach, and 10 as
ineligible. Of the 28 planted rounds with two CTs alive at first observation,
three never show a living CT within six cells during sampled post-plant time;
this count has not yet been restricted to explosions. These are **pipeline
checks**, not a Gate 4 rate or a causal
assessment. The first planted tick may lag the exact event tick by one
sampling step, and straight-line motion does not establish viable retake
path or angle coverage. The full control campaign must retain the categories,
their denominators and missingness rather than promoting the pilot figures.
