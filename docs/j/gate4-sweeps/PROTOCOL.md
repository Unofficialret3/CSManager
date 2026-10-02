# Post-J sweep input and execution protocol

This implements Gate 4 task 5 using the existing full-match engine, active pool,
physical equipment, automatic buy policy and score/OT lifecycle. It replaces
historical fixed-round sweeps; those adverse findings remain evidence to investigate.
The owner has authorized continuing the existing Gate 4 plan without approval pauses.

## Input contract

Load the unchanged external `data/match-pools/active-v1.json`. Replace exactly one
attribute for persistent team A across every pool template. Preserve all other
attributes, player identities/order, spawns, disposition, designated IGL flags,
roles, objectives, AI weights, tactic libraries, economy, weapons and format.
`TEAM` targets all five A players; `IGL` targets only designated A callers and
fails if none exists. B is unchanged. Leadership IGL and team curves must be
reported separately. Composure never modifies Consistency or vice versa.

The control value is 50, matching the supplied rosters. First prove the 50 input
has identical setup and exact event/statistics/replay hashes against frozen control
on Map1 and active BO3. The same-seed 90 run is a pipeline pilot, excluded from
estimation and candidate choice. The runner exports complete replay, raw events,
independent Java statistics, post-buy physical armor/primary category, and a signature.
Every live run is independently replayed before its signature can be emitted.
The independent Python reducer must verify every raw series before interpretation.
No engine decisions or coefficients are changed.

## Campaign definition before treatment outcomes

Applicable attribute curves are all ten `Skill` values, 50–90 in steps of 5.
Use 500 complete BO1 matches per map/value, and 200 complete active BO3 series
per value. Reuse seeds within each paired curve; never pool rounds as independent
units. Reserve new sweep seeds starting 4210000000, with 100000 per skill and
1000 per map (BO3 offset 10000). Pipeline pilot seeds are original control seeds
4204100000 and 4204200000 for compatibility only. They are outside sweep ranges.
Leadership adds an IGL-only curve using seed block 4211000000.
Composure pressure contrasts use the existing reserved 4204300000–4204300999
range, with Consistency fixed at 50; independent Consistency contrasts fix
Composure at 50. Do not count these pilots toward the 1000-pair requirement.
Validation/confirmation remain the existing reserved Gate 4 blocks, never these
exploratory attribute seeds. A curve is not an accepted policy intervention.

Primary attribute outcome is paired persistent-team A series win fraction. Report
each map separately, actual CT/T round outcomes, opening/contact timing, trades,
plants/defuses, armor/rifle/sniper eligibility, utility releases, selected tactics
and score-derived pressure context. Whole-series paired bootstrap: 2000 resamples,
95% interval, fixed reducer seed. Report every adjacent step and endpoint, including
null/adverse cells. Only equipment-eligible cells describe Rifling/Awping exposure;
absence of snipers is N/A for a sniper-conditioned effect, not proof of no mechanic.
Natural pressure subgroups are descriptive because treatment can change the score
history. They cannot establish a controlled fixed-pressure Composure slope.

Active tactics assign their own slots at round start and during phases. The runner
preserves those graphs and must not describe initial static roles as actual active
roles. Role, disposition, caller-profile and coordinated-utility comparisons need
separate declared graph/axis contrasts and readable traces; attribute results alone
cannot close those requirements. Useful utility needs its verified effect observer,
not raw release counts. No fitting to incompatible CS2 cohorts is permitted.

## Execution checklist

- [x] Test one-axis replacement, all-map consistency, IGL targeting, invalid values,
      missing IGL rejection, preservation of remaining input and baseline equality.
- [x] Pilot exact 50 compatibility on frozen Map1/BO3; replay and independently reduce
      90 pilot units without interpreting the tiny samples.
- [ ] Freeze source/content/jars/Java and immutable campaign manifest before full run.
- [ ] Execute every declared curve and retain complete signatures and all failures.
- [ ] Reduce all cells, preserve adverse Consistency/Communication/Discipline results,
      and run separate controlled-pressure, role/IGL/utility comparisons.

Runtime estimate must come from pilot wall time before campaign launch. The sample
budget is not reduced based on treatment outcomes. Impact capture currently runs
independently from its own frozen runtime; do not modify its frozen source files.
