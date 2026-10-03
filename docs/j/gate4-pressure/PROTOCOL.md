# Controlled public-importance diagnostic

Continue the accepted Gate 4 measurement-first design. Natural matchpoint/OT
subgroups are descriptive because treatment changes score history. Instead,
create two isolated diagnostic builds from accepted `65f0d2e`: replace only
`RoundPressureContext.importance()` with fixed `0` (LOW) or fixed `43/60`
(HIGH, the existing formula at tied OT 2–2 with target 3). Preserve real scores,
map-point flags, regulation/halftime/OT, economy, rosters, active graphs and RNG.
Append the fixed value and diagnostic status to the canonical pressure policy;
replay must explicitly fingerprint this changed mechanism. Never merge either
build. These intentionally fail production score-importance assertions.

This controls the **public-importance component**, not total decision pressure:
`numericDeficit + (1 - numericDeficit) * fixedImportance`. Living-count deficits
remain endogenous and can change after a decision. A low arm can still have
clutch pressure. No claim of fixed total pressure or a psychological estimate.

For each mode, compare team-A Composure 50 vs 90 with Consistency fixed at 50,
and independently Consistency 50 vs 90 with Composure fixed at 50. All other
attributes must remain identical; require neutral baseline equality for the
shared 50/50 input. Six runtime/input arms share 1,000 complete BO1 seeds
4204300000–4204300999, stratified before outcomes across all seven active maps:
Map1–Map6 receive 143 pairs each, Map7 receives 142. This retains 1,000 paired
matches per comparison and 6,000 total executions; maps are not independent
replicates. Do not reduce budgets, tune after outcomes or substitute rounds for
matches. Pilots use original control seeds, never these fresh reserved seeds.

Primary exploratory endpoint: whole-match team-A win fraction and the
Composure high-minus-low difference of paired attribute effects. Secondary:
actual-side survival/wins, duration, opening/contact timing, trades, plants,
defuses, gear-conditioned outcomes and action/utility profiles. The independent
unit is the complete same-seed match; 2,000 bootstrap samples (seed 20261003),
pointwise 95% intervals. Resample each seed's six arms together. Report every
map, side, null/adverse result and independent Consistency contrast. Downstream
RNG divergence forbids encounter/round pairing. No held-out/policy verdict.

Before population launch: observe clamp fixture fail on accepted source and pass
on each isolated build, retain focused/full test inventory without hiding expected
failures, audit all runtime class/content deltas including compiler-inlined
policy strings, freeze exact sources/jars/content, verify excluded live/replay/
parallel pilots and independent reconciliation, and review the full pipeline.
Unexpected failures block interpretation until diagnosed. The existing sweep's
root sources and runtime remain untouched. Full pressure comparisons remain open
until all units and uncertainty are independently reduced.
