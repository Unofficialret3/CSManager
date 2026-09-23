# Complete Block I before J

Date: 2026-09-21. Baseline: `6affade`. Requested scope: close the integration,
coordination, and acceptance gaps identified in the pre-J audit. This document is
written before production edits. The user authorizes the required AI/perception
integration changes; combat formulas remain unchanged unless a demonstrated defect
requires repair. No economy, armor, Molotov AI, or legacy Trade expansion is included.

## Grounded findings

- Scenario discards roster IGL designation when constructing PlayerSetup.
- StandardRound discards utility intent; GameplanPhaseExecutor has no production
  caller. GameplanChoice retains zones only, losing graph and utility identity.
- BatchRunner and SequenceRunner acknowledge with DummyController; sequence memory
  never influences its next recommendation. Viewer has a separate selection path.
- Utility readiness advances on guessed delays, not physical events, and no
  transition reads it. The checked prework requirement is therefore inaccurate.
- Enemy utility commitment has no restricted observation representation.
- I-style/quality acceptance and the complete G/H5 repetition have not run.
- Recommendation draws happen outside Engine; journal-only replay cannot generally
  reconstruct their consumption. Existing fixed-choice replay tests omit this case.

## Implementation sequence and exit checks

1. **Shared round decision contract.** Carry optional, immutable tactics configuration
   in RoundSetup: validated candidate graphs, designated profiles and permitted
   opponent memory. Retain old no-tactics constructors. Engine computes and caches
   recommendations once at the barrier, in T/CT order, using its existing RNG.
   Accept plan identity as well as legacy fixed-zone choices; validate before
   mutation. Resolve selected start-phase zones and utility; wrap the ordinary
   driver in GameplanPhaseExecutor and attach it before the first tick. Preserve
   diagnostic wrappers. Propagate roster designation; configured tactics require
   one designated IGL per participating side.
   Exit: actual standard-engine phase transitions, inventory-preserving utility
   requests, designation cost, immutable recommendation reads, invalid-input
   atomicity, swapped submission order, and no-plan regressions.
2. **Content, replay, consumers.** Add a bounded graph JSON schema around the existing
   phase definitions and typed predicates, with validation and deadline/fallback
   rules for coordination waits. Embed complete tactic configuration and choices
   in a versioned replay; reject incompatible content. Batch and viewer use Engine's
   cached recommendations and the same default acceptance. CLI can select a tactic
   library; shipped viewer rosters have real IGLs. Fingerprints include canonical
   content, settings and new policy version. SequenceRunner feeds learned memory
   back into selection; retain its explicit pre-J fixed-loadout experimental scope.
   Exit: configured batch/live/replay parity, automatic vs human acceptance,
   override replay, serial/parallel parity, library-edit identity changes, and
   real learning-driven choice changes over a sequence.
3. **Physical utility coordination and restricted evidence.** Track actual friendly
   throw/effect lifecycle with stable identities, including flash detonations that
   blind nobody. Expose immutable beginning-of-tick own-team readiness; a predicate
   may release a phase only for the current received request's actual effect.
   Never infer a successful throw from elapsed time. Every utility wait has a
   bounded, pre-agreed fallback, including death, no inventory, infeasibility and
   disobedience. Supersede unexecuted intent without deleting an airborne grenade.
   Distinguish planned requests from physical overlap reservations: real smoke
   survives the thrower's death. Retain local opportunity/friendly/overlap costs.
   Observe enemy utility only through direct permitted visibility, with source,
   tick, kind and zone; no omniscient event-stream union and no certainty from silence.
   Add reason-coded execution diagnostics for issued/delivered calls and utility
   outcomes without adding stochastic draws.
   Exit: hidden-state invariance, observed/unobserved utility, failed/dead/disobeying
   throwers, stale readiness, fallback deadlines, and physical effects surviving
   intent cancellation.
4. **Acceptance instrumentation and fixtures.** Use executable contrasting plans,
   not tag-only variants. Export selections, phase/release times, adherence reasons,
   utility outcomes and personal IGL outcomes. Fixed-plan experiments isolate cost;
   style experiments hold attributes fixed; Leadership experiments hold style fixed;
   sequence experiments use observable site commitments. Test useful and poor calls
   across Discipline/Consistency. Do not equate preference fidelity with winning.
5. **Measurements and documentation.** Freeze final runtime before experiments.
   Repeat all historical G/H5 curves and role probes with fresh ranges, reference
   integrity checks, bounded weight search, held-out validation and three-map
   confirmation. Add Leadership and I-specific comparisons. Preserve unsuccessful
   candidates and unresolved outcomes. Update BALANCE, DECISIONS, roadmap and
   prework with evidence and exact remaining capability gates; no blanket claim
   of professional realism. Run Java/Python suites and Javadocs.

## Critical review before implementation

- **Rejected: wire graphs only in the viewer.** It would leave batch acceptance and
  replay testing a different simulator. Engine owns selection and execution; both
  consumers drive the same barrier.
- **Rejected: a second recommendation RNG or stored frames.** Both evade the stated
  replay contract. Engine computes the same cached recommendation on live/replay,
  regardless of acceptance/override, before consuming any round-mechanic draws.
- **Reconsidered: core must never import tactics.** This local package convention
  created lossy flattened DTOs; the enforced architecture prohibits *module*
  dependencies, not typed collaboration within engine. Prefer explicit immutable
  engine types over duplicate graph schemas or untyped callbacks. Record the
  deliberate package-level change in DECISIONS; engine stays dependency-free.
- **Rejected: delete reservations on thrower death.** Existing reservations describe
  grenades already thrown, so deleting them would cause redundant spending while
  effects remain. Cancel only pending requests; expire physical reservations by
  actual lifetime. There is no need to invent promised landing positions.
- **Rejected: readiness from UtilityActive's zone alone.** Two players can throw in
  one zone; flash has no such event. Track throw identity through physical lifecycle,
  then project only permitted own-team facts into the restricted view.
- **Rejected: “high Leadership wins” asserted in a tiny unit test.** Unit tests prove
  mechanism; held-out paired measurements assess net quality. A failed acceptance
  gate stays visible and prompts diagnosis, never changed thresholds after results.
- **Measurement scope:** historical no-plan G curves remain an intentional control;
  they do not demonstrate active IGL effects. Run separate configured-I comparisons
  and Leadership curves. Calibration changes follow the predeclared promotion rule.
- **Sequence scope:** current seed+i rounds are a dependent experiment, not a full
  match. Do not silently call them J's single-RNG match/replay lifecycle. Fix the
  missing feedback now and explicitly document this boundary; J must introduce
  the match-owned RNG/clock across round resets before claiming full-match parity.

## Predeclared measurement ranges

All ranges below are distinct from retained H5 and pre-I measurements. Pilot
results may guide sample size and fixture feasibility, never held-out tuning.

- I development/pilot: 2,100,000 onward; reserve fewer than 50,000 seeds.
- G/H5 curves/role probes: start 3,000,000; 2,000/5,000 seeds per point,
  respectively, as in the existing protocol.
- Weight training: 4,000,000 (500); validation: 4,100,000 (500).
- Three-map confirmation: 4,200,000 (2,000), selected once before running.
- I held-out comparisons: 5,000,000 onward, disjoint blocks per experiment;
  document final sample sizes and primary metrics before those runs.
- Encounter and utility diagnostic check: 6,000,000 onward.

Status: plan and critical review complete; implementation not started at creation.
Progress, justified amendments and results will be appended rather than rewriting
the original acceptance rules after seeing results.

## Progress and critical review — 2026-09-22

The shared Engine path, roster designation, graph codec, typed plan choices,
physical utility evidence, restricted enemy observations, and replay content hashes
are implemented. Batch/live/replay and swapped-submit-order checks pass. Sequence
feedback now reaches the real next-round selection; a regression uses observations
from actual rounds and verifies the selected plan changes when carried memory changes.
The viewer defaults to designated adaptable callers and offers automatic acceptance.
A desktop check caught and fixed dialog ownership before scene construction; both
configured-tactics and historical no-plan playback smoke checks pass.

Additional review corrections:

- JSON validation alone was insufficient: programmatic RoundTactics now enforces the
  same bounded predicate depth and terminal timeout for readiness waits.
- Readiness uses a per-request throw-identity floor as well as tick/kind/zone, so a
  same-tick previous throw cannot satisfy a newly delivered request. Expired effects
  cannot release a later wait. A thrown grenade continues after its thrower dies.
- Role content contains negated predicates. Identity-based lambda `toString()` was
  unsuitable for replay hashes; negation now has a structural record representation.
- The fixed-plan cost experiment changes only the T caller's designation; CT's
  designation remains fixed. The earlier pilot toggled both and is retained as pilot
  evidence, not the final isolated estimate.
- The first natural-map utility pilot frequently timed out. Do not claim useful
  execution from a successful timer fallback. A separate, explicitly controlled
  corridor test proves AI throw → real bloom → release and unusable request →
  deadline fallback. It isolates smoke scoring and uses near-harmless combat; it is
  a mechanism proof, not acceptance of all shipped utility plans.

**Measurement amendment:** freeze the no-plan control runtime independently while
finishing IGL-specific integration tests. Its hashes are retained at
`generated/pre-j-calibration/control-runtime-hashes.json`. Final runtime must match
its no-plan event streams on paired seeds before its G/H5 results are used. Freeze a
separate final IGL runtime and its content before held-out I measurements. This allows
long independent control runs to proceed without treating differing binaries as
identical evidence.

Weight training selected `trade-belief-low`; it failed the predeclared held-out
validation on both-map improvement. No weights are promoted. The required three-map
confirmation still runs as diagnostic retained evidence; it cannot override that
failed validation gate.

### Final IGL measurement declaration (before held-out execution)

Use 1,000 paired samples per arm on arena_01 and control_01, 500 on Map1. Pilot
style and choice effects were large; these sample sizes target those effects without
claiming precision for small win-rate changes. Nineteen arms give 47,500 rounds.
Base seeds are 5,000,000 / 5,100,000 / 5,200,000 by map; add family offsets 0 style,
10,000 fixed-plan cost, 20,000 utility/Consistency, 30,000 Discipline, 40,000
Leadership. Pair only within family. Retain pointwise 95% intervals; do not interpret
multiple secondary endpoints as simultaneous guarantees.

Primary style outcome: round duration and opening/plant occurrence and conditional
timing. Primary quality outcomes: evidence-supported CT plan choice and CT win rate
at Leadership 90 versus 50, with the full nine-point curve retained. Map1's pilot
was outcome-saturated and remains a geometry diagnostic, not proof of no Leadership
mechanic. Fixed-plan cost: designated T caller's damage/kills (CT designation fixed).
Utility: actual request effects and readiness-triggered release versus timeout;
separately report CT wins, throws and enemy/friendly/self blind event counts.
Consistency and Discipline compare their declared endpoints; neither is required to
increase wins under a poor request. Missing timings remain missing, never −1 seconds
in a mean. Paired timing changes condition on both arms having an observation.

The natural-map smoke pilots did not demonstrate coordination. Detailed traces showed
feasible smoke calls losing local action competition. A final development fixture
instead requests an A-site flash from the player whose observed-threat geometry
supports it, releasing the remaining defense on actual detonation. On control_01's
50-seed pilot (2,103,000), both Consistency endpoints produced 40 real releases for
the useful request, versus zero for the unsupported request (all 50 took fallback).
No engine scoring or combat coefficient was tuned. This fixture, including its
unsuccessful requests, is now fixed for held-out evaluation.

Pilot 2 was interrupted near its last two arms by rebuilding its unsnapshotted batch
JAR (ZipException); its partial output is not acceptance evidence. Later pilots and
the final runner use frozen runtime copies. Pilot tactic configurations are retained
with each output; the final run snapshots and hashes both runtime and external maps/
tactics before execution and verifies them afterwards.

### Sequence measurement declaration — 2026-09-23

Add 100 independent sequence replicates per adaptation arm (0 versus 0.8), on Map1,
for a stationary A pattern and an A→B switch after six rounds. Each sequence is 12
actual production rounds; memory reads actual observed plants only. Stationary
seeds start at 5,300,000, switched at 5,400,000; replicate i starts at base+100*i.
The 100-step spacing exceeds the 12-round length. Compare late-half selected-site
frequency and estimate at the **sequence** level, not by pretending twelve dependent
rounds are twelve independent samples. No confidence is inferred from absent plants.
The commanded opponent pattern is an experimental label available to the reducer,
never additional knowledge supplied to the CT engine. This is 4,800 rounds.

The initial sequence runner was serial across independent replicates. After 26
completed paired replicates, execution was stopped and restarted with parallelism
**across independent sequences only**, fixed ordered output, and unchanged seeds,
sample size, scenarios and metrics. The partial serial output is retained under
`generated/pre-j-learning/`; the completed run will be `pre-j-learning-parallel/`.
This is an execution-time change, not an outcome-driven sample-size amendment.

### Critical correction before implementation — 2026-09-23

The sequence experiment's commanded A→B switch produced A plants throughout. Review
found a production bypass: `pursuePlant` always walked to the nearest site and tried
to plant on any encountered site, regardless of the latest received zone goal. The
site-specific `Push` preferences could not fix that competing action's route. This
also explains the earlier active-plan pilot's identical plant times on Map1.

Implement a narrow correction: when the local AI chooses Plant, its preparation
movement uses the latest received destination. A staging destination remains staging
until a later call; a B destination cannot plant while passing A. Keep the original
nearest-site behavior exactly when no received goal exists. Do not add another RNG,
obedience lottery, forced action selection or navigation bypass. Other local actions
remain available under the existing role/Discipline mechanism; the call supplies the
planting action's destination, not an unconditional order to choose that action.

Tests must isolate Plant with a bomb carrier, show B commitment despite nearer A,
show staging followed by a delivered B call, and preserve no-plan behavior. Rerun
all tests and runtime parity. Keep the first 47,500-round IGL run and 4,800-round
sequence run as **pre-correction diagnostic evidence**, not final acceptance. Run the
same predeclared metrics/sample sizes on fresh final ranges: active IGL map bases
5,500,000 / 5,600,000 / 5,700,000 (same family offsets); sequence bases 5,800,000 /
5,900,000 (same replicate stride). No-plan G/H5 data is usable only after event parity
with the corrected runtime; do not silently reinterpret old active-plan evidence.

## Completion — 2026-09-23

All five named integration gaps and the measurement/documentation pass are complete.
The corrected final runs use the fresh ranges declared above; earlier failed plans
and the Plant-bypass measurements are retained as diagnostics. The final sequence
has actual A→B observations and shifted CT choices. J implementation can start, with
G3 and post-I capability limits explicitly retained rather than relabeled complete.

Validation: 787 Java tests pass, all three Javadocs pass, Python has 41 passes and one
optional skip, and both actual-tactics and legacy-playback desktop checks pass.
Final no-plan event hashes match the frozen control on all 120 paired checks.
The full evidence, decisions and known limitations are in
`data/calibration/2026-09-22-pre-j/ACCEPTANCE.md`; roadmap, BALANCE, DECISIONS,
IGL-prework, batch usage and viewer documentation have been updated.

Final content review: deliberately poor-call fixtures must not become default viewer
recommendations simply because the loader walks a directory recursively. Keep those
JSON files in a separate `data/tactic-experiments/` library. The measurement runner
explicitly combines it with normal plans, and freezes both directories. This changes
catalog exposure, not the measured candidate content/order or engine behavior;
verify sampled event hashes against the frozen final matrix after the move.

The final catalog separation preserves all 285 sampled event hashes across the 19
arms and three maps; the actual viewer dialog smoke check also passes. No further
engine behavior or balance coefficients changed after final acceptance.
