# Coarse attribute study and unchanged-producer batching

The owner requested completion of pressure and style/role/caller evidence and
an attribute study that does not take twenty days. On 2026-10-05 the owner
approved a smaller study, selected **three values / 49,500 units**, and approved
an exact batching pilot. Style batching was separately approved while preserving
its complete 40,700-unit budget. These are execution and study-scope decisions;
neither approves a policy change nor closes Gate 4.

## Attribute inventory and precision

`attribute-campaign.json` declares all eleven original team/IGL axes, values
50/70/90, 200 complete BO1s on each of seven maps and 100 complete active-pool
BO3s per value. The total is 11 × 3 × (7 × 200 + 100) = 49,500 units.
Axis blocks start at 4230000000, separated by 100000; maps use offsets 0..6000
in steps of 1000, BO3 offset 10000. Values share exact seeds within every
axis/map/format cell. These blocks are disjoint from the original sweep,
pressure, style and policy-candidate cards.

The old 366,300-unit campaign and its partial records remain historical. Do not
resume it alongside this replacement, combine its partially observed Composure
results into the new estimates, or use it to choose favorable cells. New seeds
and the entire new card are fixed before new-study treatment outcomes.

Primary: persistent-team-A series win fraction. Retain 50→70, 70→90 and 50→90
paired changes plus 90−2×70+50 coarse curvature. Bootstrap 2,000 complete
three-value seed vectors with reducer seed 20261005; pointwise 95% intervals.
Keep maps separate; a pooled seven-map summary resamples within map strata,
not maps as seven independent replicates. BO3 is a separate complete-series
cohort. No pairing of dependent rounds or encounters after RNG divergence.

This replaces nine-point/five-point-step curve acceptance with **coarse
three-point effect characterization**. It does not establish a detailed curve,
optimal attribute level, monotonicity between sampled values, or policy
superiority. Budgets are fixed for cost and scope, never stopped when an outcome
becomes favorable. A conservative normal-approximation precision bound for a
paired win effect is approximately ±13.9 percentage points per 200-seed map
cell and ±19.6 points per 100-seed BO3 cell (the seed difference is in [−1,1]).
These are planning bounds, not reported confidence intervals; observed bootstrap
intervals govern interpretation. Small effects can remain unresolved.

Retain all original secondary map/side/equipment/duration/contact/trade/plant/
defuse/utility/tactic/pressure profiles, including adverse and null results.
Gear and endogenous score contexts are descriptive. Unsupported mechanics stay
N/A. Controlled Composure-versus-Consistency pressure retains its separate full
6,000-unit card. Style, readable traces, calibration and policy confirmation
retain their separate requirements.

## Batching and evidence

Use the exact frozen `Gate4SweepBatch` / `Gate4StyleBatch` binaries with their
existing COUNT argument. Each JVM loads content once and executes its chunk
serially. Every match still receives its own seed/RNG and complete canonical
replay. Concurrency is only across independent JVMs/matches.

The new scheduler pins its own code/card/options and the original frozen runtime.
Original batch protocol and every raw series remain in `batches/`. Packaging
copies complete raw exports into the established `unit-NNNN/series-0001` layout,
records batch origin, and normalizes only the outer experiment protocol to the
single original seed/count=1. Original unchanged Python checkers independently
verify events, statistics, equipment and canonical identities before writing any
unit record. Invalid seed, incomplete exports and partial units fail closed.

One owner lock prevents competing captures. Existing retained units are fully
revalidated across independent Python processes before fresh execution. Complete
orphans reconcile; partial evidence remains available for audit. On failure,
pending chunks stop and active chunks finish exporting; their evidence remains.
`stop-after-batch` requests a graceful stop. Less than 15 GiB free stops creation.
No production Java, protected AI folders, frozen runner dependency, map or atlas
is changed by this work.

## Measured pilot status

The retained pilot is `generated/gate4-batch-pilot-20261005/`. All 32 batched
BO1/BO3 value-50/90 units pass independent single-unit checks. Sixteen same-seed
cold/batched comparisons have exact event/statistics/replay signatures. Across
eight identical value-50 seeds: BO1 67.76 s cold versus 41.86 s batched (1.62×);
BO3 128.07 s versus 94.04 s (1.36×). Four concurrent eight-unit arms retain all
32 exact signatures and finish in 154.50 s under retained-record audit load.
This mixed pilot overrepresents BO3 and is not a full-study completion promise.
The 50-unit warm pilot completed 200 units across four JVMs in 432.23 s; all 200 signatures match retained original units. The all-style compatibility pilot completed 44 batched units; each of its 22 first-unit complete identities matches the excluded frozen producer pilot.

The scheduler must pass review and pilots before production launch. Capture
completion is separate from full reduction and readable trace acceptance.

## Automatic completion and status

`finish_campaign.py style` and `finish_campaign.py attribute` are running with
source-pinned analysis stages. They require the complete exact card inventory and
released capture ownership before reducing any population. A stopped or dead
capture with missing units fails closed; it is never reported as complete. Their
state files and stage logs live in `generated/gate4-style-completion/` and
`generated/gate4-attribute-completion/`. Full population JSON outputs are
`population.json` in those directories. Original raw per-round event, equipment,
pressure, tactic and impact profiles remain in independently verified unit records.

The style follow-up runs all 88 predeclared readable observations after the full
population reduction. Its output is `generated/gate4-style-readable-v2/INDEX.md`.
The second observer-neutrality pilot passed all 22 excluded contexts with exact
complete-series identities and independently checked first-two completed contexts,
map order, side-local rosters and complete one-second sampling coverage. Source,
classes and frozen producer runtime fingerprints are linked to the pilot; retained
trace bytes are checked on resume. Missing graph roles remain explicitly unknown.
Raw throws and graph requests do not establish effective utility or useful support;
spacing and potential crossfire are descriptive geometry without LOS. BO3 endpoints
aggregate played maps; separately named map endpoints are forced-map BO1 arms.
No behavioral-acceptance checkbox closes from running this machinery.

2026-10-07 trace-context correction: RoundContext.mapIndex is the original setup-pool index, not the position in the resolved short play-order list. A forced Map4 regression reproduced the previous out-of-range lookup; the Java observer and independent Python validator now use the exact setup-pool mapping. All 22 newly fingerprinted neutrality contexts pass again in `generated/gate4-style-trace-pilot-v3/`, and a fresh BASELINE-Map4 trace independently verifies complete identities, pool context, roster and sampling coverage. Earlier readable output is retained in `generated/gate4-style-readable-before-map-index-fix/`. The style completion watcher was refreshed after the expected source-drift stop; capture producers/cards and the attribute watcher are unchanged.
