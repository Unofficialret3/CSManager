# Spatial AI §2.1 design

The binding requirements are docs/j/THROUGH-J-COMPLETION.md §2.1 A–F and
roadmap.md. The user requested autonomous planning, implementation by subagents,
and separate review. This document records implementation choices, not exemptions.

## Ownership and information

Keep the existing team planner, action candidates, role/disposition filtering and
single-stream additive Gaussian action noise. A deterministic spatial evaluator
realizes an already chosen action; it does not add noisy action candidates or new
attributes. Inputs are static geometry, own state, received calls, decayed beliefs,
public objective state, permitted observations and own-team positions/intents.
No hidden enemy positions, enemy intentions or unobserved hazard preferences.

The evaluator produces a destination, route and attention intent. Movement,
turning, perception and combat remain tick-based and authoritative. Ordinary
spatial reviews share the existing 30-tick action cadence. New calls, objective
changes, invalid routes, strong evidence and urgency may invalidate a commitment.
Use a switching margin for equivalent destinations; reservations are soft.
Plant/defuse/pickup retain exact targets and existing interaction locks. Retake
approach selection must yield to feasible entry/defuse before the bomb deadline.

## Static analysis

Extend the existing map-analysis namespace with an immutable cell atlas, stable
row-major cell IDs, connected components using Pathfinder's neighbor rules,
directional sight opportunities/boundaries, range, clearance, escape connectivity
and objective travel fields. Cover every walkable cell, including disconnected,
unzoned and sight-blocking walkable cells, recording degenerate cases explicitly.
Do not build an all-pairs visibility or route matrix. Directional samples describe
opportunities; exact LOS remains authoritative and validates selected shortlists.

Generate expensive artifacts offline, with schema/analyzer versions, canonical
geometry hash and movement/LOS assumptions. Reject malformed/stale supplied data;
missing data uses documented deterministic reconstruction for custom maps. Share
immutable indexes across rounds/matches with a bounded cache; never share mutable
attention or beliefs. Replay identity includes the spatial algorithm/artifact
identity or exact reconstruction contract. Do not promote raw dense-contact files:
they are unstamped sampled opportunities, not occupancy probabilities.

## Position and route policy

Discover at most 32 position candidates using spatial/objective indexes, including
current commitment and useful approaches. Score normalized/capped objective,
directional exposure, useful angles, support/trade, escape, role, travel and
redundancy terms. Reachability and legality are hard constraints. Compare the
shortlist offline against exhaustive evaluation; deterministic fallback discovery
must find reachable candidates when shortlists fail. Limit detailed route queries
to four queries total per review, including the bounded fallback.

Route cost is time plus nonnegative permitted-information risk. Preserve A*'s
admissible heuristic and stable ties. Consider direct and risk-aware corridors;
retain the route until meaningful invalidation. Never force detours for variety.
Check objective deadlines against travel and interaction time and select direct
routes when safer alternatives would fail. Audit every tactical movement call.
Fire policy stays gated by the existing capability requirements.

## Facing and diagnostics

Share atlas approaches; provide actual route preview/next corner to facing.
Preserve geometrically valid attention anchors across cell changes, dwell and
evidence interrupts. Distribute coarse belief support over plausible approaches
without duplicating evidence. Keep observable-target priority, existing turn cap,
pre-turn teammate coverage and actual cone/LOS observation credit. Blind players
gain no observation credit. Physical dynamic blockers remain detection truth;
preference inputs must be filtered to permitted observations.

Expose immutable bounded diagnostic snapshots of candidates, score components,
evidence, rejection/switch reasons, committed destination/route and attention.
Text and viewer consume snapshots without rescoring or RNG. No mandatory
unbounded per-tick diagnostic history in background simulations.

## Predeclared budget and acceptance

Capture the untouched source baseline 9f78e2a and content hashes before behavior
changes. Use fixed active-map full BO1 fixtures and a BO3 fixture; separate cold
content/atlas loading from warm simulation. Record CPU, wall time and peak memory,
rounds/ticks and completion status so changed match lengths are visible.

Budget: warm CPU and wall time per simulated tick at most 1.35× baseline median;
full-match raw costs also reported, never hidden by normalization. Additional
retained static atlas memory at most 32 MiB for the seven active maps; total
process peak RSS at most baseline +128 MiB under the same harness. Offline atlas
generation at most 120 seconds for Map1–Map7. Any breach is a failed acceptance
requiring optimization or an explicit owner scope decision, not retroactive growth.

Controlled fixtures cover directional cover/support/escape, urgent retakes,
post-plant defense, alternative and single corridors, disconnected/diagonal cells,
corner and retreat facing, information invariance, blindness/smoke/team coverage,
objective completion, RNG/diagnostic/cache/replay/parallel equivalence. Preserve
poor and regressed examples. Active-map traces must cover sites/sides/roles.
Implementation evidence cannot grant later calibration or human play-feel approval.

## Review clarifications before implementation

Measurement protocol: seeds 210100–210106 force Map1–Map7 respectively in full
BO1s; seed 210107 uses default active-pool BO3 veto. Use the same loaded roster,
rules and tactic content, recorded via replay manifests and source/content hashes.
One unmeasured full-fixture warmup, then three measured identical repeats per
fixture. JVM: `-Xms512m -Xmx2g -XX:+UseSerialGC`, one simulation worker, no concurrent
test/benchmark jobs. Record runtime/JVM/OS/hardware and external `/usr/bin/time -l`
peak RSS on this Mac. Process CPU includes GC; timing includes session construction
and simulation, excludes hash/evidence serialization. Cold content/atlas loading
is a separate interval. Compare medians of per-repeat CPU/tick and wall/tick for
EACH fixture separately, not a pooled median. Every fixture must meet 1.35×;
raw match totals/rounds/ticks/completion remain visible. No automatic retries:
an externally interrupted run is retained and labeled invalid before rerunning.
Run this cohort after each behavior slice, with a single-repeat diagnostic probe
allowed during development but never substituted for acceptance. All fixtures must
finish normally. Atlas retained size uses conservative field/array/object accounting
documented beside its implementation, excluding serialized JSON size as a proxy.

One spatial review owns at most four A* calls TOTAL across destination and route
selection (a direct and a risk-aware query each count). Atlas components find a
reachable deterministic fallback without A* per rejected cell; reserve the fourth
query for that fallback when needed. If no route fits the work budget, keep a
still-legal commitment, otherwise stop with an explicit diagnostic reason and retry
at the next ordinary review. Repeated identical invalidations are coalesced by
action/goal/objective/evidence version; at most one spatial review per player per
tick. Deadline crossing invalidates once per objective, not continuously. Record
query counters in diagnostics and test these bounds.

Retake ownership: the action selector retains its existing action list and Gaussian
mechanism. Spatial realization may move a Hold toward an entry, but cannot silently
start a Defuse interaction. At existing scheduled/strong-trigger action reviews,
urgent feasible defuse has guaranteed deterministic priority for the already legal
Defuse action after all existing candidates have been scored with their normal RNG
draws; a finite bonus is insufficient because Gaussian noise is unbounded. Trace
this objective-deadline override separately from ordinary scores. Received staging
goals cannot veto this urgent transition. Preserve physical action legality and
interaction locks; do not create new candidates or bypass inventory/side constraints.
No extra action review or RNG is introduced solely for deadline crossing.
The urgency window includes up to 30 ticks until the next action review, actual
continuous-position travel, interaction duration/remaining progress and safety
margin. Tests must start from retake Hold and demonstrate completed defuse in a
feasible case. This is a deliberate deadline constraint on action scoring, not a
new action candidate/noise/attribute model; impossible deadlines are reported.

Hazard preference knowledge is an immutable per-player snapshot shared by route and
facing. Own/team utility announcements may expose their planned/observed cells and
timing; enemy utility is added only when its effect is actually observed through
the prior facing cone and authoritative LOS while not fully blind. Known effects
expire at their declared observed lifetime, with source/tick recorded. Authoritative
blockers always remain in detection/observation-credit paths. Do not infer a hidden
effect merely because a remote hypothetical ray would be blocked. Fire route
preference remains disabled unless its capability gate has separately passed.

Approach identity is a stable world-cell anchor ID (row-major grid index), separate
from observer-specific angular bins. Preserve an anchor across movement only while
its static geometry remains valid. Discovery must retain current commitment and
objective-critical cells, find a reachable fallback whenever one exists, and include
the named useful cover/support/escape alternatives in controlled fixtures. For
active-map fixed sampled queries, report best-score regret against exhaustive
evaluation with all components in the same units: maximum allowed regret 0.10 of
the declared normalized score span and zero missed legal objective-critical targets.
Retain every miss. These limits are declared before implementation results exist.
