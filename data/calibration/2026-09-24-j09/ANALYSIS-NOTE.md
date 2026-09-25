# Analysis clarification before held-out outcome reduction

The two maps reuse the same seed range. Although each match owns an independent
engine/RNG, treating all 128 seed/map pairs as independent for a pooled uncertainty
estimate would ignore possible cross-map correlation from common random numbers.
Therefore compute per-map intervals over 64 paired differences and the pooled interval
over **64 seed clusters**, averaging the two maps' differences within each seed.
Use mean ± 1.96 × sample-standard-deviation / sqrt(cluster count), labeled approximate.
This is a conservative analysis correction, not a coefficient, cohort or stopping change.
All 256 held-out match rows are retained. The protocol's pooled 17.3-point worst-case
precision estimate assumed independent map samples and is superseded by the clustered
worst-case 24.5-point estimate. Report actual intervals without a superiority gate.

`mean_a_pressure` is the mean across alive team-A player-ticks within each match,
including ticks without a score reevaluation; it is exposure, not a count of noise draws.
Aborted matches are retained and excluded only from completed-match win differences;
any incomplete pair and its denominator must be reported explicitly.
