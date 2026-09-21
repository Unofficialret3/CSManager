# Block I — IGL implementation prework

Status: proposed Block I implementation plan, reviewed on 2026-09-15;
pre-I utility prerequisites and deferred-work placement updated on 2026-09-17.
Temporary working document; Block I itself is not implemented.
The initial placeholder was committed as `17da1bd` before the review.

The [roadmap](roadmap.md) remains authoritative. Recommendations below are proposals,
not silently accepted changes to the roadmap. Once a design is accepted and implemented,
move its rationale to `DECISIONS.md`, its results to `BALANCE.md`, and update roadmap
acceptance explicitly. Names below describe responsibilities; they are not a demand
for one Java class per name.

## 1. Recommended implementation order — start here

**2026-09-17 prerequisite update:** H5's measurement pass and the local utility repair
with focused validation are complete; see
[the H5 follow-up review](data/calibration/2026-09-16-utility/FOLLOW-UP.md) and
[the measured baseline](data/calibration/2026-09-17-local-utility/REPORT.md).
The sequence below can start. Shared execute/utility coordination belongs in P3–P6;
repeat the full calibration protocol at P10. Open professional timing/economy gaps
do not create a circular prerequisite for implementing the layers that address them.

### Pre-I readiness — complete

This checklist covers the H5 follow-up prerequisites, not Block I's own P0/P1 work.

- [x] Repeat H5 against the extracted D6 cohort and preserve the weight decision:
  [H5 report](data/calibration/2026-09-16-utility/REPORT.md), committed as `1c4228a`.
- [x] Implement local flash/smoke opportunity and procedural landing-cell selection,
  with friendly-exposure, inventory and overlapping-friendly-throw costs.
- [x] Preserve information boundaries: decayed zone beliefs, no hidden enemy position
  or facing reads, and no positional samples for confirmed-dead enemies.
- [x] Test useful throws, unsupported spawn grouping, geometry, reservations and
  hidden-state invariance; 479 Java tests passed, plus 37 Python tests and one skip.
- [x] Measure the repaired policy and Consistency interaction on fresh paired seeds;
  preserve both the rejected development pass and final 5,000-round comparison in
  [the local utility report](data/calibration/2026-09-17-local-utility/REPORT.md).
- [x] Record remaining limits without claiming professional-distribution acceptance.
  The repaired Consistency endpoint is unresolved; opening/trade timing still needs work.

**No H5 follow-up implementation prerequisite remains before starting I.**
During-I tasks are attached to sections 4.4 (P3), 8 (P4), 7.4 (P6) and 13.4 (P10).
Post-I work and capability gates are in section 13.5. Start P0/P1 next.

### Block I order

**First task: P0/P1, shared round construction and configured batch/viewer parity.**
Keep this a refactor with an explicit correction for the viewer's missing configuration.
Do not add tactics, Leadership or combat costs in the same patch.

| Order | Deliverable | Why this comes next |
|---|---|---|
| 1 — P0/P1 | Shared standard-round setup, ownership contract and parity fixtures | Batch and viewer must execute the same inputs before their results can validate tactics. |
| 2 — P2 | Single-round decision barrier, typed inputs, replay journal and restricted decision-view contract | Establish deterministic selection and information boundaries before behavior changes. Full multi-round orchestration waits for P9. |
| 3 — P3 | Two manually selected, single-phase plans with fixed player bindings | Prove objectives change real actions and movement before building a phase graph or selector. |
| 4 — P4 | Received intent integrated with existing role rules and Discipline | Calls must be executable and their conflicts understood before a selector can be judged. Preserve F6's per-rule disobedience. |
| 5 — P5 | IGL designation, profiles, transparent cached selection and Leadership | Different plans already have measured consequences; now evaluate who chooses them and why. |
| 6 — P6 | Bounded phase graph, conditional calls and recipient-specific delivery | Extend the proven goal executor with knowledge-based transitions and synchronization. |
| 7 — P7 | Explicit personal calling cost | Isolate its effect with fixed plans before combining it with automated selection in acceptance experiments. |
| 8 — P8 | Viewer tactic choice, suggestion selected by default, shared replay path | The human interface uses the already-tested protocol. It may begin after P5; final checks include P6/P7. |
| 9 — P9 | Fixed-loadout round sequences and opponent memory | Test cross-round learning without pretending to implement J's full match rules. |
| 10 — P10 | Held-out behavioral evaluation, log review and documented acceptance | Complete I only when execution, style, quality, cost and learning claims have evidence. |

The core design is a **small typed gameplan above the existing player AI**. Begin with
one phase, then grow into a bounded phase graph. Goals express what to accomplish;
local AI still chooses legal movement and combat behavior. Weight presets alone cannot
express coordination; scripted walking paths are brittle when contact or deaths occur.

**First useful milestone:** fixed controllers select one of two contrasting plans;
batch and a programmatically configured live session execute identical recorded inputs.
Interactive tactic cards come later in P8. This avoids making the first milestone depend
on a viewer interface that has not yet been built.

**Scope gate:** H1–H4 smoke/flash behavior, H5 measurement and the local repair now
exist. Their completion permits starting I; it does not certify coordinated executes.
Only claim utility-heavy plan support once P3/P4/P6 actually execute it and P10 measures
it. Molotov AI, controlled effect fitting and full J match capabilities remain gated.

The detailed stages are in section 12; alternatives and unresolved product choices are
in sections 4–11 and 15. Do not build nine disconnected I-features: selection depends
on executable plans, adherence depends on defined intent, and learning depends on
persistent session state.

## 2. What the repository actually provides

| Area | Current state | Consequence for I |
|---|---|---|
| Decision protocol | `Engine` handles `MatchStart`/`Acknowledge`; `isFinished()` means that placeholder protocol is resolved. `submit()` checks phase but does not validate decision content. | Do not treat it as a finished match controller. Add a real state machine and strict submission validation. |
| Round ownership | `RoundSimulator` drives movement, perception, combat, timers, then calls `Engine.advanceOneTick()`. | Avoid recursive stepping when making Engine own round progression. Separate public advancement from the internal clock increment. |
| Setup | `MatchSetup` contains only `MapId`; batch `Scenario` contains the usable roster/map/weapon/weight inputs. | Introduce engine-owned setup values; engine cannot depend on batch DTOs. |
| Batch/live parity | `BatchRunner.play()` supplies scenario weights, dispositions and role assignments. Standard `LiveRound` constructs players without roster dispositions, loads default weights and supplies no role assignments. | Extract shared production construction before adding more configuration. Preserve CombatLab as an explicit test mode. |
| Player actions | T Push / CT Hold candidates target A or B; Peek/Reposition are site oriented. Rotate is a relabel of a changed zone objective. | A `MID_CONTROL` tag alone does nothing. Add plan-zone candidates and check site assumptions before using non-site goals. |
| Role adherence | F6 already filters candidates through role rules and adds role bonuses; Discipline already matters. | Integrate call adherence with this mechanism; avoid a second unrelated disobedience lottery. |
| Knowledge | Each player has a zone-based `BeliefState`; sight reports travel through delayed comms. | A global union of current teammate sightings would bypass Communication. Build a restricted IGL information view. |
| Combat | `Combatant` feeds shared timing formulas; `tReact` uses Reaction and GameSense. | Add explicit contextual calling load, not mutated permanent attributes. |
| Events | Combat/objective events plus `UtilityThrown`, `UtilityActive`, `PlayerBlinded`, `FireDamage` and `FireKill` exist; tactic/call events do not. | Extend formatter/export/hash/viewer together. Fire events existing does not imply complete fire statistics or neutral-export support. |
| Local utility | H1/H2 smoke/flash effects and H4 AI exist; `UtilityPlanner` adds knowledge-based targets and resource value. H3 exposes fire APIs, but Molotov AI and hazard-aware AI routing are absent. | Reuse local planning; add received utility intent and coordination in P3/P4/P6. Do not advertise fire-plan support. |
| Tactics/J | `tactics/` has package scaffolding; full J lifecycle/economy is absent. | Cross-round learning needs a bounded pre-J harness; economy-dependent content stays gated. |
| Calibration | H5 and focused local repair validation are complete; full F7/G3 distribution acceptance remains open. | Preserve the post-repair baseline and repeat G/H5 at P10; timing movement alone is not acceptance. |

Source entry points:

- [Engine](engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java),
  [RoundSimulator](engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java),
  [MatchSetup](engine/src/main/java/io/github/unofficialret3/cssim/engine/core/MatchSetup.java).
- [BatchRunner](batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java),
  [LiveRound](viewer/src/main/java/io/github/unofficialret3/cssim/viewer/LiveRound.java).
- [TacticalAi](engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalAi.java),
  [TacticalContext](engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/TacticalContext.java),
  [RoleAssignment](engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/RoleAssignment.java).
- [BeliefState](engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/BeliefState.java),
  [Comms](engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/Comms.java),
  [DuelModel](engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/DuelModel.java).

## 3. Boundaries and invariants

### 3.1 Responsibility split

```mermaid
flowchart TD
    Setup[Validated setup and tactic library] --> Session[Engine session / round lifecycle]
    Session --> View[Immutable team decision view]
    View --> Recommend[IGL recommendation]
    Recommend --> Controller[AI accepts or human overrides]
    Controller --> Submit[Validated decision and input journal]
    Submit --> Plan[Active gameplan]
    Plan --> Calls[Recipient-specific delivered calls]
    Calls --> AI[Existing TacticalAi and role rules]
    AI --> Sim[Movement / perception / combat]
    Sim --> Observations[Permitted team observations]
    Observations --> Memory[Opponent tendency memory]
    Memory --> View
```

- `engine.core`: lifecycle, clock, one RNG, immutable setup, input acceptance, events.
- `engine.tactics`: plan definitions/validation, execution state, IGL selection,
  call semantics, opponent tendencies. No JavaFX or batch dependency.
- `engine.ai`: converts received goals into local candidates and adherence behavior.
- `engine.perception`: knowledge and delivery contracts. Reuse concepts, not an
  unrestricted reference to live world state.
- `engine.combat`: one explicit, testable calling-load effect.
- `batch`: JSON/CLI adaptation, experiments, export and independent sample scheduling.
- `viewer`: presents a cached recommendation, collects an input, renders output.

Engine stays dependency-free Java. Use the project's existing JSON-loading approach
for any engine-owned loader, or decode into engine values outside it; do not add a
JSON dependency to engine to make this feature easier.

### 3.2 Determinism contract

Replay becomes **setup + seed + accepted input sequence + rules/content version**.
Content identity must cover map, weapons, roles, AI weights, tactics, IGL settings and
policy version; an ID without its content hash is insufficient for an edited tactic.

One RNG is created per session/match and passed to every stochastic consumer.
Document ordering at each new draw site. Parallelism remains across independent
sessions, never across teams or rounds within a learning session.

The recommendation is generated exactly once per decision point, in stable team
order, and cached. Opening or repainting the UI never recomputes it. Replay generates
the same recommendation and consumes the same draws, then submits recorded choices.
If a human overrides, the already-consumed recommendation draws are retained. A replay
version mismatch fails clearly; it must not silently produce a different match.

At round start, both teams receive views from the same pre-submission state. Resolve
both recommendations before applying either choice. Buffer valid responses, then
commit both selections and their canonical input/event records in stable team order
once the barrier is complete. UI arrival order must not affect hashes. A buffered
response cannot be replaced without an explicit protocol extension; duplicate or stale
responses are rejected. Partial choices may be saved in a separate resumable checkpoint,
but are not yet a committed round-input batch. The second team must not inspect the
first team's selected plan. Lock the round until both valid decisions arrive.

Keep AI/human origin and wall-clock arrival metadata outside canonical simulation events.
Full replay/debug logs may contain both teams' plans, but the playable view only receives
its own team's private decisions. Merely hiding a card while exposing the full event
stream to the player-facing presenter is not an information boundary.

Hashes identify content; they do not preserve it. A portable replay must embed immutable
setup/content snapshots or bundle the exact hash-addressed files. Record a compatible
engine/rules version and reject unavailable or mismatched content. Historical runtime
support is a separate commitment; do not promise arbitrary cross-version replay.

Invalid/duplicate/stale input must not consume RNG, append accepted input, or mutate
plans. Include decision-point ID, round identity, team identity and tactic revision in
the response contract. Repeated reads of pending state are pure.

### 3.3 Time and state ownership

Stage the lifecycle work: P2 handles one real round and its two-team input barrier.
P9 adds repeated rounds and retained memory. Agree on clock/round identifiers in P2,
but do not build regulation scheduling, economy or a general session framework early.
Keep the legacy tick-only API through a clearly delimited compatibility path while
migrating its callers; do not silently redefine `isFinished()` for existing tests.

Use an explicit lifecycle such as `CREATED → AWAITING_ROUND_DECISIONS → RUNNING →
ROUND_ENDED → AWAITING_ROUND_DECISIONS / FINISHED`. Match completion is distinct from
waiting for a decision. Public tick advancement is forbidden while waiting.

Engine should own progression, with RoundSimulator remaining the round mechanic.
The existing call from RoundSimulator to `Engine.advanceOneTick()` must become an
internal clock operation before Engine's public step delegates to RoundSimulator.
Otherwise the refactor creates recursion or double ticks.

Keep one monotonic session tick and record `roundStartTick`; expose round-relative
elapsed ticks for plan deadlines and statistics. RoundState keeps its round timers.
Reset players, combat, per-round beliefs, pending comms, commitments and destination
reservations each round. Retain only explicitly match-scoped IGL memory and the RNG.
Audit/export code currently assuming a zero-based single-round clock must be migrated
or kept behind the independent-round adapter; do not feed absolute ticks into its
frame indexing unchanged.

## 4. I1 — Gameplan model and execution

### 4.1 Alternatives

| Approach | Strengths | Costs / failure modes | Recommendation |
|---|---|---|---|
| Weight preset per tactic | Very small integration, easy initial comparisons | Cannot express staging, synchronization or conditionals; names risk becoming cosmetic | Use only for an early plumbing fixture, not the final format |
| Scripted paths/timestamps | Predictable choreography | Brittle to deaths, contact and map edits; contradicts goals/priorities requirement | Reject as the main abstraction |
| Small typed phase graph | Explainable, serializable, supports objectives and conditional transitions | Needs explicit transition/timeout/conflict semantics | Preferred |
| General scripting language / behavior-tree editor | Extremely flexible | Interpreter, safety, debugging and authoring complexity before the mechanics are established | Defer |

A phase graph is a finite collection of named states with validated transitions. Start
with forward-only transitions and a terminal fallback. Add loops only when a concrete
tactic needs them, with visit limits and defined timeout behavior.

### 4.2 Proposed content shape

A `GameplanDefinition` needs:

- schema version, stable tactic ID/revision, map identity/content compatibility, side;
- display name, deduplicated archetype tags, supported feature requirements;
- five assignment slots, referencing roles and optional named zones;
- initial phase and bounded phase definitions;
- phase goals, priority ordering, readiness requirements and deadlines;
- explicit transitions and a safe fallback.

An active `GameplanState` owns current phase, phase-start tick, participant assignment,
last issued call revision and bounded transition bookkeeping. Historical traces belong
in the output, not an ever-growing list consulted by the decision algorithm. Do not put
this runtime state into the immutable JSON definition or reuse mutable plan state across samples.

A goal might be “contest MID”, “hold A”, “stage outside A until released”, or “attack B”.
It does not specify exact walking cells. Pathfinding and destination reservations
continue choosing physical routes/stopping cells. Add a goal only with a concrete
candidate/execution consumer; unsupported goals cannot silently become Hold.

P3 implements only single-phase goals with fixed assignments. Multi-phase readiness,
branching and evidence predicates are P6 work. Define two concrete contrasting fixtures
first, then finalize the phase schema against those examples; avoid building a general
graph framework before a goal can move a player.

Example for P6, expressed as semantics rather than a prematurely fixed JSON schema:

1. **Spread:** two members cover approach zones, two gain mid information, bomb carrier
   stages safely. Each slot has a zone objective and a priority.
2. **Choose:** on credible evidence of resistance at A, consider the B transition;
   otherwise use a time-bounded default. No information is an unknown state.
3. **Commit:** issue the attack call, release the entry group and preserve the lurker's
   separate objective. Entry role controls order within the released group.
4. **Post-plant:** use the bomb event to enter the post-plant goal set. CT plans have
   defense/rotation/retake phases instead of reusing T assumptions.

Every readiness wait has a deadline and participant-death policy. Waiting for a dead
entry forever is an engine bug. Track observed readiness of surviving assigned members;
if a required capability is gone, transition to a documented degraded fallback.

### 4.3 Tags, tempo and structure must have consumers

Tags describe actual plan behavior and feed profile matching. They are not performance
multipliers. Use a documented mean of unique tag affinities for v1, not an unnormalized sum:
duplicating a tag must never boost selection. Adding a genuinely different tag may
change affinity, so normalization alone cannot prevent dishonest labeling. Reject
contradictory tempo tags. Cross-check author-supplied tags against
plan features where possible; an `EXECUTE` label cannot substitute for an executable
commit phase.

- **Tempo:** staging deadlines, information-gathering phases, release conditions;
  not faster running or shorter reaction time.
- **Risk:** preference for uncertain openings, commitment with lower evidence, or
  exposed objectives; not a hidden damage bonus. Buy risk waits for J.
- **Structure:** specificity of assignments, coordination gates and how much choice
  the call leaves locally. It is not a duplicate of Discipline: structure describes
  the instruction; Discipline describes whether a recipient follows it.

Start with a small hand-authored pool per side/map: fast hit, measured default and
split/control on T; balanced defense, committed coverage and retake-oriented defense
on CT where mechanics support them. Grow toward five useful selectable plans rather
than padding the pool with five labels. A map-specific library is expected.

Validate missing zones, duplicate slots/IDs, wrong side, unbounded graphs, missing
fallbacks and unavailable features before play. Reachability validation uses static
connectivity from assigned spawns and between required goal regions; it must allow
multiple reachable cells within a zone. Runtime obstruction from H still needs bounded
retry/fallback. Static validation cannot guarantee a route will remain traversable. A
content file requiring smoke/flash effects can use the existing H mechanics, but a
coordinated-utility requirement is unavailable until its intent/readiness consumers
exist. Molotov-AI and economy requirements remain unavailable; reject them explicitly.
An unimplemented economy predicate must not be treated as false.

### 4.4 During I — P3 utility intent and capability validation

- [x] Define typed utility objectives using kind, tactical zone/purpose and assigned
  participant. Keep exact landing cells and opportunity evaluation in `UtilityPlanner`;
  do not introduce authored watch areas or scripted throw coordinates. Done:
  `engine.tactics.UtilityObjective(UtilityKind kind, ZoneId zone)` carries no landing
  cell; `engine.ai.UtilityPlanner.plan()` does the bounded geometry search itself.
- [x] Distinguish a requested throw, a feasible local opportunity, an executed throw
  and an observed effect. A plan request is neither enemy evidence nor proof of success.
  Done as four distinct types: `UtilityObjective` (requested), `UtilityPlanner.Plan`
  (feasible opportunity), the `UtilityThrown` event (executed), `UtilityActive`/
  `PlayerBlinded` events (observed effect).
- [x] Validate supported kinds, side/map zones and participant capability. Missing
  inventory or no feasible local target must have a bounded fallback, not an endless wait.
  Done: `GameplanLoader` rejects an unsupported kind (including `MOLOTOV`) at load
  time; `UtilityPlanner.plan` returns a zero-value `Plan` rather than blocking when
  nothing is feasible (no dedicated "doesn't hang" test exists, but the AI is a
  per-tick scorer with no waiting state to hang in).
- [x] Keep single-phase P3 useful without synchronization; add release/readiness gates
  in P6. Do not enable `UTILITY_HEAVY` solely by giving a plan that tag. Done:
  `TacticArchetype.UTILITY_HEAVY` has exactly one reference in `engine/main`
  (`TeamPlanEvaluator`'s risk-scoring weight) - nothing else branches on it.

Exit check: a fixed plan can request useful smoke/flash behavior through the existing
local scorer while no-plan behavior retains the post-repair baseline. Unavailable
Molotov/economy content fails validation rather than silently degrading to Hold.

## 5. I3 and I5 — Designation, profile and quality

IGL designation is a team leadership assignment, separate from F6's tactical Role.
An IGL can also be an Anchor, Support, Entry, etc. Exactly one member of each five-player
team is designated; any member is eligible. Designation uses stable player identity,
not the current CT/T side or incidental list ordering.

Every player gets a valid `IglProfile`, even when inactive. Proposed neutral defaults
keep old roster JSON loadable; new tactic-enabled scenarios require explicit designation.
Keep legacy independent-round fixtures supported through an explicit legacy adapter,
not by silently choosing “the highest GameSense player” behind the user's back.

Profile contains canonical ordered tag preferences, risk tolerance and adaptability.
Expose the initial tempo/risk/structure controls as an interpretable editing projection
of this profile, rather than introducing eight independent sliders. Document scales and
normalization. Reject NaN/out-of-range input; deep-copy collections.

Add Leadership only with its first implemented consumer. Retain compatibility
constructors/defaults for Attributes and update every attribute-copy path, roster
loader, fingerprint, batch sweep and viewer input together. The earlier Discipline
copying bug is a direct example of what to test here.

Recommended separation:

- GameSense controls how evidence is interpreted: uncertainty/staleness and situational
  estimates, within the knowledge the IGL possesses.
- Leadership controls decision reliability in the team-plan evaluator, including
  the reliability of applying that interpreted evidence to a call.
- Adaptability controls how quickly accumulated evidence changes the preference for
  repeating or abandoning a style.
- Communication governs message delivery; Discipline governs recipient adherence.

Avoid making Leadership another Communication value or a direct team-wide aim buff.
A low-quality aggressive leader and a high-quality aggressive leader retain the same
style preference; their ability to choose an appropriate instance differs.

## 6. I6 — Recommendation and assignment

### 6.1 Start with an inspectable evaluator

For each compatible plan, compute and log separate components:

```text
score = styleAffinity + estimatedTacticalValue - estimatedRiskMismatch
estimatedTacticalValue uses current evidence, feasible assignment and opponent memory
Leadership-dependent error applies to that value estimate, not to tag preferences
```

This is a proposed decomposition, not calibrated coefficients. Memory contributes to
the situation estimate once; do not count it again as an additive adaptive bonus.
Separate safety/compatibility gates from preference scores. Normalize components,
list their input evidence, and tune only after fixed-plan experiments demonstrate
that the underlying alternatives have real consequences.

A plan's tactical advantage must come from execution. Roster-fit scoring may predict
whether someone is suitable for a slot, but it never adds a combat “chemistry bonus”.
Early assignment should use authored slots plus explicit player bindings. Only after a
fixed-assignment baseline exists, consider a separate improvement: for
five players, exhaustive enumeration of 5! = 120 assignments is small and transparent:
score feasible mappings with deterministic tie-breaking and honor pinned assignments.
Compare this with a greedy assignment baseline. Do not start with a general optimizer.

### 6.2 Selection approaches

| Method | Pros | Cons |
|---|---|---|
| Deterministic argmax | Easiest to debug and validate | Repetitive; small score changes abruptly change choices |
| Score plus bounded seeded error, then argmax | Visible quality mechanism; stable call order; inspectable mistakes | Error scale requires calibration and can hide a poor evaluator |
| Softmax sampling | Smooth variety | Temperature mixes style, randomness and quality; harder to explain a poor choice |
| Online search / simulated rollouts | Could evaluate consequences | Expensive, difficult information boundary, extra RNG/rollout semantics; unnecessary initially |

Recommended sequence: deterministic argmax for plumbing and evaluator tests; then
bounded error in estimated tactical value scaled by Leadership, keeping profile
preferences unchanged. Noise on the entire score could make a weak IGL ignore their
style and could accidentally rescue a poor evaluator; reduced noise alone is no proof
of better leadership. Fixed candidate ordering and documented draws
make choices reproducible. Do not copy F3's Gaussian noise merely for consistency:
team decisions happen at a different rate and need their own justified error model.

The recommendation object should contain selected tactic/revision, assignment,
component scores, top alternatives and concise reason codes with evidence confidence.
Render user prose from structured reasons. The system should be able to explain
“preferred fast plan, but recent observed mid resistance favored B” without inventing
knowledge it did not have.

Both human acceptance and AI acceptance submit the same typed selection. A human
choosing a different plan triggers that plan's deterministic assignment process; it
does not reuse the recommended plan's incompatible slot mapping. Assignment evaluation
is pure, uses own-roster information, and consumes no RNG on UI selection or submit.

Before I9, round-start evaluation has no current-round enemy sightings. It may use
known map/side, own roster, fixed loadout and explicit priors. Do not fabricate “current
resistance” to make the first-round selector appear situationally intelligent.

## 7. I2 — Conditional calls and knowledge

### 7.1 Small predicate vocabulary

Use typed predicates and ordered transitions: elapsed round/phase time, own survivor
count, known bomb state, observed teammate readiness, fresh enemy confidence in a
zone, and explicitly estimated resistance. Allow a small bounded `all`/`any`
composition. Reject arbitrary expressions or executable strings.

Define three outcomes for evidence-dependent predicates: true, false, unknown.
Unknown must not pass “B is weak”. Lack of a sighting is not proof of emptiness.
A weak-site estimate needs positive evidence, coverage assumptions and a freshness
window, with those assumptions visible in the trace.

Evaluate once per simulation tick at a fixed point after pending incoming information
is delivered and before local action decisions. Current movement/perception later in
that tick becomes eligible on the next tick. This avoids iteration-order advantages.
Choose at most one transition per team/tick, using explicit priority then stable ID.
Keep a proposed next phase separate from each recipient's effective intent: issue a
revisioned call, but change that recipient's role/goal constraints only on delivery.
Otherwise a global phase read bypasses the delay. Evaluate synchronized follow-up
conditions against recipient-effective readiness, not the issue timestamp.
Use minimum phase duration, evidence persistence and terminal fallback to prevent
oscillation. Event-triggered optimization can come later, after semantics are tested.

### 7.2 Whose knowledge?

Recommended live information view: the designated IGL's direct observations and
received reports, plus explicitly public facts and a defined own-team status channel.
Do not expose `RoundState`, mutable players or the complete EventStream to the selector.
An immutable snapshot should make forbidden reads impossible through its API.

Own-team locations/readiness need an explicit rule: propose coarse team status known
to the caller, with a timestamp, separately from enemy reports. This is a modeling
choice, not an accidental consequence of having all Player objects in memory.
Recommended v1 own-team status is a coarse zone/readiness snapshot at the beginning
of the tick, excluding actions/movement later in that tick. This is an explicit perfect
own-team coordination approximation; do not claim that existing Communication models
readiness reports. A delayed readiness channel can be a later measured extension.
The viewer's playable selection panel uses this same information. Keep the existing
omniscient debug renderer visibly separate from the restricted play perspective.

### 7.3 Delivery and dead IGL policy

Do not reuse sight `PendingComm` by disguising a tactic as an enemy belief. Introduce
a typed call payload with team, issuer, revision, recipients, issue/delivery tick and
expiry. Reuse delivery principles and shared timing policy where appropriate.

Round-start plans are agreed before the clock starts. Dynamic mid-round calls require
delivery. Recommended first delivery model: fixed positive tick delay, no drops, and
explicit revision/expiry rules. This isolates instruction delivery from perception
noise; Communication still affects the reports reaching the IGL. Do not claim that it
already affects outbound orders. Communication-dependent delay/drop is a separate
experiment if needed. Do not import the sight drop curve without testing team calls.

An older call is superseded only when the recipient receives a newer revision, not
when an unseen newer call is issued globally. When multiple deliveries are due, process
stable team/recipient/revision order; apply only the highest due valid revision.
Expiry and impossible goals invoke a defined local fallback. Issue/delivery events
must expose which revision actually controlled the player at the next review.

Recommended initial death behavior: the selected plan and already issued calls persist;
new live evidence-based choices stop when the designated IGL dies. Already agreed
timed/objective transitions continue when a recipient can evaluate their prerequisites;
a transition requiring a fresh team decision does not. Automatic objective fallbacks
still operate. Classify transitions as pre-agreed or caller-issued in the schema so
“plan persists” cannot accidentally mean either permanent staging or ghost calls.
No mid-round redesignation in v1; next round the designated player returns. An alternative is dead-IGL calling from limited team reports, but that
needs an explicit spectator/communication contract. Record this as a product decision
before implementing it; do not accidentally create an omniscient dead commander.

### 7.4 During I — P6 utility coordination and observed evidence

- [x] Add timestamped, recipient-effective readiness for designated throwers and
  entry players. Release conditions must distinguish throw execution, smoke bloom
  and flash detonation; issuing a call alone cannot release the group. Done:
  `ReadinessStage` is exactly `CALLED, THROWN, BLOOMED_OR_DETONATED`;
  `UtilityReadiness(thrower, stage, tick)` carries the timestamp;
  `GameplanPhaseExecutor.advanceUtilityReadiness()` drives the transitions. Tested
  in `GameplanPhaseExecutorUtilityReadinessTest`.
- [ ] Define what recipients know about planned/executed friendly utility. Extend the
  current round-local reservations through that contract; do not consult future
  actions or an omniscient enemy utility-event stream. **Status (2026-09-21,
  documentation audit): partially implemented, differently framed.** Readiness
  gates transitions correctly (a call alone can't release the group - the
  functional requirement above), but `UtilityReadiness` lives inside
  `GameplanPhaseExecutor`'s private state, not exposed via `RestrictedRoundView` as
  an explicit per-recipient knowledge fact the way `TeammateReady`/`TeammateStatus`
  expose positioning knowledge. Left unchecked: the "recipients query this as
  typed knowledge" framing specifically is not built.
- [ ] Expire or supersede planned reservations on delivered call changes, death,
  lost inventory or failed opportunity. An already thrown grenade continues its
  physical lifecycle; cancelling a call cannot cancel its flight/effect. **Status
  (2026-09-21): partially implemented.** Readiness freezing on death is real and
  tested. The separate, pre-Block-I `TacticalAi.utilityReservations` mechanism
  (teammate throw-overlap avoidance) expires only by elapsed time
  (`untilTick() &lt;= now`) - no expiry on call change or lost inventory was found.
  Left unchecked: this specific trigger set is not fully wired.
- [ ] Give every coordination wait a deadline and a degraded fallback. Handle late
  recipients, a dead thrower, failed throws and a teammate who disobeys the call.
  **Status (2026-09-21): the mechanism is real** (`ElapsedRoundTicksAtLeast` is a
  timeout `CallPredicate`; `TransitionKind.PRE_AGREED` transitions keep evaluating
  after the designated IGL dies, unlike `CALLER_ISSUED`; `Fallback` is a real
  degraded action) **but not exhaustively verified against every individual
  coordination wait site** - left unchecked pending that fuller audit, not because
  the capability is missing.
- [ ] Represent observed enemy utility commitment as sourced, dated evidence under
  the restricted view. Unobserved utility is unknown; no report does not prove a site empty.
  **Genuinely open (confirmed 2026-09-21, not stale tracking): no enemy-utility-
  commitment belief type exists anywhere in `engine.perception` -
  `BeliefState.java` explicitly states utility scoring is "not a belief-state
  concern." This is a real capability gap in Block I, not documentation debt.**

Exit checks: hidden enemy utility mutations cannot change a call given identical
permitted observations; late delivery cannot act early; failed readiness cannot
deadlock an execute; shared reservations reduce redundant throws without granting
perfect future teammate knowledge. Use the chosen IGL/death policy consistently.

## 8. I7 — Discipline and local autonomy

A received call contributes goals/constraints to the same local decision process that
already consumes RoleRules. **Preserve F6's per-rule, disposition-specific disobedience
semantics.** The earlier recommendation for one combined obedience roll would replace
an explicitly chosen design and is withdrawn.

Recommended integration: translate the latest received intent into an effective role
binding and a small set of call-aware rule inputs. Resolve contradictions before
filtering. Rebind an Anchor's permitted zone on a delivered rotation rather than add a
second opposing zone restriction. Deduplicate equivalent restrictions by semantic key
and retain stable rule order. New restrictions use the established RoleRule mechanism;
there is no additional blanket “obey the IGL?” roll. Multiple genuinely different rules
may still have their existing distinct rolls; trace which applies.

A future shared adherence roll is an optional F6 redesign requiring its own rationale,
regression evidence and explicit decision—not a prerequisite for I. Keep no-plan
behavior and draw order unchanged. Separate tactical restrictions from physical legality
and preserve the existing nonzero disposition-driven chance of disobedience.

Write a conflict table before coding:

| Conflict | Proposed behavior |
|---|---|
| Dead/immobilized player receives call | Store/expire according to delivery rules; never break engine action locks |
| Mandatory bomb survival task vs stale staging call | Emergency objective fallback wins; log why |
| Anchor hold vs valid delivered rotation call | Call explicitly releases/rebinds the role's zone; do not leave mutually exclusive rules |
| Entry before release | Stage/cover preference and role restriction with existing disobedience chance; release lifts the tactical restriction. It is not a physical hard gate. |
| Low Discipline | Can select legal local alternatives; cannot teleport, ignore a defuse lock or see hidden enemies |
| Disconnected destination / dead required participant | Degraded plan fallback; no infinite wait |

Received plan revisions may trigger a tactical review, but repeated reads of the same
revision must not reset commitment every tick. Preserve soft destination spacing.
A call supplies objectives and priorities, not a second movement controller.

**During I — P4 utility integration:**

- [x] Feed only the latest received utility intent into the existing role/adherence
  mechanism. Add no second obedience roll and no direct bypass to `throwFlash`/`throwSmoke`.
  Done: `TacticalAi.applyGameplanUtilityCall(playerId, Optional<UtilityObjective>)`
  sets/clears a preference consumed by the existing scoring pipeline, never calling
  `throwFlash`/`throwSmoke` directly. Tested in
  `TacticalAiGameplanCallMutationTest.applyGameplanUtilityCallSetsAndClearsAnEntry`.
- [ ] Preserve local opportunity, friendly-exposure, inventory and overlap costs.
  A utility-focused call can change priorities; it cannot manufacture enemy certainty
  or turn unsupported spending into a guaranteed throw. **Status (2026-09-21): the
  "can't manufacture certainty" half is directly confirmed** -
  `UtilityPlanner.REQUEST_ZONE_BONUS_MULTIPLIER`'s own Javadoc states it multiplies
  "an already-positive local opportunity; it can never turn a zero-opportunity
  target positive." **Friendly-exposure/overlap cost preservation specifically was
  not independently reverified in this pass** - left unchecked pending that.
- [ ] Treat received readiness/teammate intent as an explicit input to local planning,
  replacing the current movement-only proxy where justified. Retain a no-plan default.
  **Not reverified in this pass** (2026-09-21) - left unchecked, no evidence found
  either way.
- [ ] Trace declined, delayed, infeasible and disobeyed requests separately. Test good
  and poor utility calls across Discipline levels; compliance is not identical to winning.
  **Status (2026-09-21): likely a real, narrow gap.** General call-disobedience
  machinery exists and is tested for zone/role calls (`ForbidRule`,
  `ForbidElsewhereRule`, `EffectiveDisciplineTest`), but no utility-specific typed
  trace distinguishing *why* a utility call wasn't followed was found -
  `applyGameplanUtilityCall` just silently sets or doesn't set a preference, with
  no distinguishing outcome event, and no test names reference utility-specific
  disobedience.

Measure adherence opportunities, compliance and deviations by reason. Higher Discipline
should increase adherence under matched conditions; it need not increase win rate when
the leader gives a bad call. Never use “higher Discipline always wins” as acceptance.

## 9. I4 — Personal IGL cost

Alternatives:

- Reduce stored GameSense: cheap but wrong in scope; harms perception, inference and
  team judgment as well as personal combat, and mutates a stable skill.
- Flat damage/aim penalty: easy to observe, but poorly matches attention burden and
  can accidentally double-penalize particular weapons.
- Explicit calling-load context in reaction timing: focused and independently testable.
- Time-varying call workload: potentially richer, but introduces duration, accumulation,
  overlap and tuning before the base effect is established.

Recommend a constant, explicit personal attention cost while designated IGL in v1,
represented in combat context and applied once to reaction acquisition. A candidate
implementation reduces only the GameSense contribution inside `tReact`; Reaction and
the player's stored attributes remain unchanged. Reuse the same formula path in
ongoing combat and isolated combat tests. A zero-cost context reproduces old behavior.
A GameSense-only reduction vanishes at GameSense 0; test that boundary explicitly.
If the product requirement is a nonzero cost for every possible IGL, compare an additive
bounded attention delay instead. Choose one mechanism after this boundary test, rather
than layering both penalties to force an aggregate result.

Do not interpret the roadmap's illustrative “15% performance” as a target coefficient.
Measure timing changes and personal combat outcomes with fixed calls first, then test
team outcomes with the selector enabled. Otherwise stronger decisions can mask the
personal cost. Leadership should not simultaneously erase the cost without a separate
mechanic and evidence. Dynamic workload can be a later experiment.

## 10. I8 — Viewer override and replay

The viewer pauses on a pending round-start decision and displays:

- compatible tactic cards with concrete goal summaries and style tags;
- the cached IGL suggestion selected by default;
- concise reasons and restricted situation information;
- “Continue” to accept, plus explicit override selection;
- optional auto-accept for subsequent round starts, as consumer behavior.

Simulation time does not advance while the user thinks. Speed controls only affect
how a running session is drained. Avoid a synchronous blocking dialog inside engine;
`Controller.decide` can remain convenient for batch while the viewer submits later.

Record both accepted choices, including default acceptance, as a canonical team-ordered
round batch once the barrier resolves (section 3.2). Persist each completed batch;
invalid clicks do not become replay entries. Partial submission recovery, if offered,
uses a separate checkpoint and preserves the same eventual canonical order. Inputs
need enough identity to reject stale UI callbacks after restart. Do not save frames as
the authoritative replay.

Tests: identical seed/setup/input history produces the same event hash in batch,
live stepping, fast-forward and replay. Viewing suggestions repeatedly has no effect.
Human acceptance equals AI acceptance; an override changes only the accepted plan
and its legitimate downstream consequences. The UI cannot select an unavailable plan.

**Known limitation (P8d, flagged 2026-09-21):** `RoundStartRecommender`/`TeamPlanEvaluator`
draw from the match's single `Rng` during `LiveRound` construction, before the
`RoundStart` barrier resolves. The replay contract above has no step that re-consumes
those recommendation-computation draws, so a viewer session that shows a real
recommendation is not yet replay-reproducible under it. This is latent, not broken —
nothing today writes a replay from a viewer session — but resolve it (e.g. recording
the draw count, deriving recommendation noise from a separate stream, or having Engine
compute recommendations at the barrier) before P9 or any later slice wires live-viewer
sessions to replay persistence.

## 11. I9 — Opponent tendencies across rounds

### 11.1 A separate memory model

Reuse E's ideas—confidence, source, timestamps, uncertainty—not its exact record.
`EnemyBelief` describes one enemy in one zone during this round. Opponent tendencies
are aggregate beliefs across opportunities: early mid aggression, observed site
commitment, rotation response. They need denominators, context and round identity.

Start with a small, explainable weighted-count model with explicit priors and a bounded
evidence window. Defer an independently tunable decay curve.
A tendency stores observed opportunities, positive observations, confidence/support,
side/map context and last update. Avoid a black-box classifier until there is enough
labeled evidence to justify it.

For example, “early mid pressure in 3 of 4 rounds where we observed mid” is a useful
input. “3 of 10 rounds” is misleading if mid was unobserved in six. Deduplicate shared
reports of the same underlying observation so five comm messages do not create five
independent sightings. Do not train from omniscient positions or unseen opponent plans.

### 11.2 Learning cadence and adaptation

Collect a bounded round observation summary; update persistent memory at round end.
Live phase calls read current-round knowledge; next-round selection reads accumulated
memory. Adaptability controls response speed, while quality determines how well those
observations are interpreted and used. Avoid applying adaptability both to memory decay
and score mixing without specifying the combined effect.

A simple first policy is a fixed-size recent-round evidence window plus an
adaptability-controlled update toward its estimated tactical implications. The window
bounds memory and prevents old rounds from permanently dominating a changed opponent.
Use one documented update coefficient driven by adaptability; keep window size fixed
across profile comparisons. In a no-opportunity round, add no negative evidence.
At minimum adaptability the tactical read stays fixed; at maximum it follows the latest
supported estimate. Test those endpoints and sparse observations explicitly, including
stationary opponents and opponents that change behavior mid-sequence. High adaptability should recover faster after a real
change, but may overreact more to noise; it need not dominate on every seed.

Separate memories by opponent identity, map and opponent side. Reset positional beliefs
at every round; reset tendency memory for a new opponent/session. Side switches change
which memory is relevant. Persistence across matches belongs to a later scouting design,
not an implicit static cache.

V1's round-end summary contains only information that reached the IGL while alive,
plus public facts; discard pending round-local reports at reset. Instant post-round
union of every teammate's unreached sightings would add a new debrief mechanic.
If that is desired later, define it explicitly. Changing the designated IGL between
rounds reinterprets the same permitted raw team history under the new profile/quality;
it must not retroactively create observations or inherit the former caller's biased
score as ground truth.

### 11.3 Resolve the I-before-J dependency explicitly

Preferred: add a bounded sequence harness using the shared session lifecycle, fixed
loadouts, fresh round state, one session RNG and persistent IGL memory. It is a learning
experiment, not a regulation CS match. It does not invent economy, halftime or overtime.
A specified side schedule can test memory partitioning without implementing J's rules.

Alternative: defer all I9 until J. This is less infrastructure now, but means Block I's
cross-round DoD remains open. Do not claim success using independent `seed+i` rounds
whose memory resets. In the sequence mode, parallelize whole sequences and bootstrap
at the sequence level; rounds within one learning run are dependent samples.

## 12. Implementation sequence and reviewable slices

Each slice should leave a working program. Keep structural refactors separate from
behavior changes so an event-hash difference has a plausible explanation.

| Slice | Work and likely touchpoints | Exit criterion |
|---|---|---|
| P0: contracts | Agree on ownership, canonical input order and knowledge boundary; record later product decisions with defaults; capture parity fixtures | P1/P2 prerequisites agreed; later choices do not block the refactor |
| P1: shared round construction | Engine-owned immutable setup/runtime factory; adapt Scenario and standard LiveRound; preserve CombatLab | Same default events; configured live and batch now agree on weights/dispositions/roles; engine has no project dependency |
| P2: lifecycle + input journal | Extend Engine/DecisionPoint/Decision/Controller; validate single-round two-team barrier and restricted view contract; separate internal clock stepping; canonical input serialization | No ticks while pending; invalid inputs are atomic; fixed-controller replay matches |
| P3: I1 vertical slice | Typed single-phase plan/loader/validation, fixed assignments, non-site objectives; two contrasting plans; utility intent/capability contracts (§4.4) | Plan changes real goals; utility requests use local feasibility; unsupported kinds fail validation |
| P4: I7 integration | Role/call conflict semantics, existing per-rule adherence, revision-triggered review, utility intent and deviation traces (§8) | Discipline changes compliance; utility calls preserve local costs and knowledge boundaries; locks hold |
| P5: I3/I5/I6 | Designation, profiles, Leadership consumer, cached evaluator using restricted view, fixed bindings, recommendations/reasons; optional assignment optimization separately | Same-style quality and different-style comparisons are measurable; recommendation reads are pure |
| P6: I2 | Live restricted snapshot, bounded phase graph, typed predicates, recipient-effective transitions/calls, utility readiness/reservations (§7.4) | Hidden-state mutation cannot change a call; late/dead/failed throwers cannot deadlock an execute |
| P7: I4 | Explicit calling load through Combatant/timing path; compatibility defaults | Isolated personal cost measured with fixed plans; no change to stored skills or non-IGL context |
| P8: I8 | Viewer selection/pause/auto-accept and replay loader using shared session | Live/instant/replay hashes agree for identical accepted inputs |
| P9: I9 | Sequence harness, observation summaries, tendency memory, adaptive scoring | Learns observable patterns, recovers from changes, retains no cross-session state |
| P10: acceptance | Batch exports/sweeps, adversarial tests, held-out experiments, full G/H5 repeat and utility/Consistency checks (§13.4) | I DoD claims have evidence; unresolved H/J/G gates and post-I work (§13.5) remain explicit |

P6 and P7 are independent once their inputs exist, but implement/review them separately.
UI can start after P5, yet final acceptance must also exercise conditional calls and memory.
No need to build a tactic editor in this block: validated JSON authors the first custom
plans, and the viewer selects them. A later editor can write the same schema.

## 13. Measurement and testing plan

### 13.1 Instrument before tuning

Add structured events or a versioned diagnostic stream for recommendation, selected
plan, phase transition, call issued/delivered, adherence/deviation and memory update.
Keep ground-truth debug facts separate from information permitted in the player view.
If full candidate diagnostics are optional, enabling them must not change simulation
behavior or RNG draws; distinguish diagnostic-output hashes from canonical event hashes.

Core metrics, with explicit denominators:

- selected-plan/tag distribution per eligible decision;
- first contact/acquisition/kill distributions and fraction of rounds with an opening;
- early-contact probability within a predeclared time window;
- plant probability plus plant-time distribution conditional on a plant;
- phase duration, release time, transition reasons and timeouts;
- compliance per applicable received-call review, plus reason-coded deviations;
- IGL personal combat timing/outcomes at fixed plan and matched attributes;
- team outcomes and learning changes across sequences.

“Opening duels per round” in the roadmap needs operational definition: a first opening
is at most one per round, and may occur in almost every round. Use early-contact
probability and first-contact timing to measure tempo; do not rename all engagements
as openings. Similarly, binary round-result variance is determined by win probability;
it cannot independently demonstrate “riskier style”. Define risk through exposure,
commitment under uncertainty and distributions of round consequences.

### 13.2 Test layers

1. **Contracts:** schema errors, profile normalization, all-zero preferences, empty
   compatible pools, invalid designation, unreachable zones, no-op defaults, deep
   immutability, side/map filtering.
2. **Lifecycle:** two-team barrier, stale/duplicate inputs, no RNG on rejection, no
   double ticking, round-relative deadlines, one RNG across a sequence. Submit team A
   then B and B then A: canonical inputs/events must match. A one-team checkpoint
   must not start the round or reveal that plan to the other team.
3. **Execution:** death during staging, lost bomb carrier, objective lock, anchor release,
   call supersession, full/disconnected zones, fallback without a viable branch. A call
   issued but not delivered must not change recipient goals; IGL death must not halt
   pre-agreed timeout fallbacks or enable new evidence-based calls.
4. **Information:** two worlds with identical permitted observations but different hidden
   enemies yield identical recommendations/transitions given identical RNG state.
   Repeated relays do not inflate evidence; unknown is not weak/empty.
5. **Behavior:** fixed plans first; then profile, Leadership, Discipline and adaptability
   one factor at a time. Test IGL cost under a fixed controller before measuring combined
   selector/cost effects, including GameSense 0 and a zero-cost context.
6. **Integration:** byte-identical live/batch/replay across Windows/macOS CI; serial versus
   parallel independent sessions; changes in diagnostics/UI cadence do not affect play.

### 13.3 Experiments and acceptance

Use a staged experiment matrix, not every possible combination at once:

- Fixed-plan feasibility on Map1 and controlled maps, both sides and swapped team labels.
- Same roster/skills, contrasting profiles: verify choice and tempo effects.
- Same profile, contrasting Leadership: compare estimated decision quality in known
  fixtures, then held-out team outcomes across varied opponents. A fixed bad evaluator
  must not be mistaken for low Leadership.
- Same chosen plan, IGL cost off/on: isolate the personal burden.
- Good and deliberately bad calls across Discipline levels: separate obedience from wins.
- Stationary/changing scripted opponent policies across whole sequences: measure learning.

Use paired seeds where appropriate, but acknowledge that different branches consume
RNG differently; equal seeds do not preserve every later combat draw. Unit fixtures
isolate mechanisms, while larger paired experiments measure net outcomes. Declare
training/validation/held-out ranges and primary metrics before tuning. Start with a
pilot to estimate variability, then choose sample counts and a meaningful effect size;
do not promise that an arbitrary 100-round comparison proves the DoD.

Higher-quality leaders should make better decisions on average across the declared
scenario suite, not win every round or always defeat every style. Profile acceptance
requires behavioral differences, not merely different selected names. Measure roster
fit through actual assignment/execution failures, never an artificial synergy bonus.

Use real demo distributions as plausibility references under the existing D6 gates.
Do not assign Leadership values to real teams from aggregate stats, infer intent from
revenge kills, or force small fixtures to reproduce Mirage timing. Re-run the encounter
audit to track blind openings, trades and stacking as tactics evolve. Existing F7/G3
acceptance remains open until its own evidence supports closure.

### 13.4 During I — P10 utility and calibration acceptance

- [ ] Preserve `H5-v3-local-utility` as the pre-I baseline. Structural P0/P1 changes
  require default event parity; subsequent behavior changes need new fingerprints.
- [ ] Rerun the complete [G/H5 protocol](data/calibration/2026-09-16-utility/PROTOCOL.md):
  all attribute/side/map curves, role probes, bounded weight selection, separate
  validation and three-map confirmation. Declare fresh seed ranges before tuning;
  reuse the audited D6 cohort without pretending utility effects were fitted from it.
- [ ] Repeat Consistency 50→90 under the final utility policy and both useful/poor
  call fixtures. The pre-I endpoint +5.0 pp [−0.66, +10.66] remains unresolved; neither
  delete the attribute nor reverse its mechanic to fit one fixture.
- [ ] Compare utility count/timing, enemy versus friendly/self exposure, redundant
  throws, readiness failures and execute release timing. Distinguish raw overlapping
  blind events from unique effects, assists and effective blind uptime.
- [ ] Rerun encounter diagnostics and shared opening/first-damage/trade-delay
  distributions, including 2/3/5-second sensitivity. First damage is not first sight;
  a matching five-second trade rate does not imply a matching delay distribution.
- [ ] Keep spatial timing out of the weight-selection loss and retain J-gated metrics.
  Record non-improvements as well as improvements in BALANCE, decisions and roadmap.

Exit criterion: coordinated utility and IGL style/quality have measured consequences
under restricted information. Full professional-distribution acceptance stays open
where map, effect, armor or economy capabilities still prevent a defensible comparison.

**Status note (2026-09-21): §13.4's checklist as written above (rerun the complete
G/H5 protocol, repeat Consistency 50→90, full encounter-diagnostic reruns) was
explicitly NOT executed in the P0-P9 implementation session. That checklist is a
standalone statistical/calibration campaign against `data/calibration/2026-09-16-utility/PROTOCOL.md`
- millions of simulated rounds via `tools/refstats`, a genuine one-shot promote/
don't-promote weight decision - not a coding task, and the session's own P10 slice
was scoped down to what is (agreed explicitly with the user rather than assumed):
adding a second real committed CT arena_01 fixture (`ct-stack-a`, alongside the
existing balanced `ct-default-hold`) so I9's tendency-driven scoring has at least
one real, non-degenerate candidate to demonstrate against; three tests proving that
real simulated rounds, real accumulated learning and real committed fixture data
compose correctly together (`TeamPlanEvaluatorTest.realCommittedCtFixturesScoreCorrectlyAgainstARealisticTendency`,
`SequenceRunnerTest.realAccumulatedLearningProducesARealPositiveScoreForTheRealLeaningFixture`,
and an adversarial test for `SequenceRunner`'s documented overlapping-seed-range
hazard). The full G/H5 rerun above, and every item in §13.5's table below, remain
genuinely open - do not read this slice's completion as satisfying §13.4's exit
criterion in full.**

### 13.5 After I — explicit follow-up and capability gates

| Open work | When / prerequisite | Required evidence before claiming completion |
|---|---|---|
| Controlled grenade-effect fitting | After I; independent extraction may run alongside I without blocking it | Conditional LOS, orientation, distance and overlapping-exposure data; fit flash/smoke/fire effects separately from aggregate win rate. |
| Fire statistics and neutral export | Before **any Molotov AI or fire-dependent tactic** is enabled | Java and shared neutral metrics handle `FireDamage`/`FireKill`, including friendly damage/deaths; extend golden parity tests and remove the current explicit export rejection only when supported. |
| Hazard-aware AI routing and Molotov decisions | After I; alongside the fire integration gate above | Actual AI uses H3's cost-aware routes; bounded fallbacks handle fire-obstructed goals; tests cover damage, avoidance and information limits. The existing fire API alone does not satisfy this. |
| H1b legacy Trade expectation | Separate follow-up **before reusing `engine.combat.Trade`** in a production path | Smoke-aware information/expectation tests for that API. It is not called by the current round simulator, so it does not block I's local smoke/flash path. |
| Full post-J calibration | After armor/economy/buy decisions and full-match lifecycle exist | Repeat G/H5 with capability-appropriate cohorts and fresh held-out seeds; reassess gated ADR, round duration, plant and side-win comparisons. |

Do not turn these items into silently enabled I features. Keep direct-throw-only
geometry, sparse zone sampling and current-facing prediction limits visible until
separate evidence justifies richer trajectories or prediction.

## 14. Main risks and mitigation

| Risk | Mitigation |
|---|---|
| Several new layers change behavior simultaneously | Fixed-controller vertical slice and one behavior change per review |
| Plan selection works but actions remain A/B-only | Trace plan objective → candidates → chosen action → physical movement |
| Omniscient team planner bypasses E | Restricted immutable views plus hidden-state invariance tests |
| Human override changes RNG consumption | Generate/cache both recommendations once; replay follows same path |
| Two obedience mechanisms fight each other | Rebind/deduplicate intent through existing per-rule adherence; specify emergency precedence |
| Staging deadlocks | Bounded waits, survivor-aware readiness and validated fallbacks |
| A “strong” IGL just chooses one overpowered tactic | Multiple counter-scenarios, held-out opponents, fixed-profile comparisons |
| Tactical changes hide geometry/facing defects | Keep encounter audit and report those outcomes separately |
| I9 silently implements an incomplete full match | Explicit fixed-loadout sequence mode; J owns regulation/economy |
| Feature tags promise nonexistent H/J behavior | Capability validation and unavailable-plan explanations |
| Too much infrastructure for a solo project | Small typed schema; no script language, tactic editor or rollout search initially |

## 15. Decisions to settle before application implementation

These do not block this planning document. Recommended defaults are supplied so a
future implementation can start from concrete choices rather than repeat the review.

| Decision | Recommended default | Alternative and tradeoff |
|---|---|---|
| Who controls progression? | Engine lifecycle owns the round; simulator advances mechanics through an internal clock seam | Separate permanent session facade is easier initially but leaves two competing lifecycle abstractions |
| Plan representation | Small typed, initially forward-only phase graph | Weight presets are cheaper but cannot express I2/coordination |
| Player information | Same restricted team view as IGL; debug omniscience stays separate | Omniscient play is possible, but is a deliberate balance asymmetry |
| Dead IGL | Plan persists; no new live conditional calls; objective fallbacks remain | Dead calling needs a defined information/communication contract |
| Dynamic call delivery | Fixed positive delay, reliable delivery, recipient-effective revision | Drops/Communication-dependent delay may add realism but require separate calibration |
| Leadership effect | Bounded error in estimated tactical value; profile parameters stay fixed | Broad tactical/combat boosts are harder to identify and tune |
| Calling cost | One explicit personal reaction-context effect | Dynamic workload is richer but much more complex |
| Assignment | Authored slots/pins first; deterministic 120-mapping evaluation is a separate improvement | Greedy is simpler but can miss a clearly better joint assignment |
| I9 before J | Fixed-loadout sequence harness using the same lifecycle | Defer I9 and explicitly leave that part of I open |
| Mid-round human input | Out of v1 scope; conditional AI calls only | Human mid-round pauses require a separate game-design decision |

## 16. Critical review findings and changes

| Finding in the first draft | Correction in this revision |
|---|---|
| Single adherence roll contradicted the established F6 decision | Preserve per-rule disobedience; rebind and deduplicate intent instead |
| Restricted knowledge view appeared after the selector | Define its contract in P2 and consume it in P5; add live evidence in P6 |
| Input arrival order could leak UI timing into events/replay | Buffer both responses and commit in canonical team order |
| Global phase changes could bypass call delivery | Separate issued intent from recipient-effective goals and revisions |
| “Plan persists after IGL death” was underspecified | Distinguish pre-agreed transitions from fresh evidence-based calls |
| First slice required phase graphs and implied an early interactive UI | Prove fixed-bound single-phase plans first; tactic cards remain P8 |
| Leadership noise could erase style or merely reward a flawed evaluator | Apply error to tactical estimates, preserve preferences, require outcome validation |
| Unbounded history could defeat adaptation | Fixed evidence window, one adaptation rate and explicit missing-observation handling |
| Replay hashes did not ensure replay content remained available | Require bundled snapshots/content plus version compatibility |
| Planning ahead could be mistaken for permission to skip H | H5/local prerequisites are now complete (§1); coordinated utility still requires P3/P4/P6/P10, and fire/economy features retain explicit gates (§13.5). |

Remaining uncertain choices—especially dead-IGL calling, cost at GameSense 0, and
whether outbound orders should depend on Communication—are explicit alternatives,
not claims resolved by this review. Measure them when their implementation slice is
reached. Only P1/P2 contract decisions need settling before the first refactor.

## 17. Suggested first implementation session

Start with **P0/P1 only**: write the setup ownership contract, add a configured
batch/live equivalence fixture, and extract shared standard-round construction.
Keep the default event stream unchanged in that refactor; demonstrate the intentional
configured-viewer correction separately. Do not add tactics, Leadership, cost or call
noise in the same patch.

Then implement P2 with a fixed controller and recorded round-start selections. Only
when lifecycle/replay tests pass should P3 make those selections affect real goals.
That ordering gives every later gameplay change a reliable execution and measurement
foundation, and keeps each review small enough to understand causally.
