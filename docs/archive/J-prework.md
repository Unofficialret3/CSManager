# Block J — Full-match implementation plan

**Documentation location (2026-10-10):** Archived engine implementation/design document. Historical status below is retained; current manager work follows [roadmap2manager.md](../../roadmap2manager.md), and remaining A–J acceptance is tracked in [THROUGH-J-COMPLETION.md](../j/THROUGH-J-COMPLETION.md).

Status: accepted by the user; implementation started 2026-09-24. J-00 design snapshot
and J-01–J-10 foundation/equipment/buy-planner/regulation/series-veto/replay-stats/pressure/consumers
slices are implemented; a full BO1/BO3/BO5 series with veto, halftime, overtime,
side-conditioned opponent memory, full-series replay and event-derived statistics is
mechanically available, running today against a placeholder seven-map pool since the
real map pool is being authored separately (see roadmap.md's flagged gap).
J-11 map-independent technical work is now locally validated; cross-OS and final
map/calibration acceptance remain open.
Read `roadmap.md` first; it remains authoritative.

**Active-pool update (2026-09-25):** Map1–Map7 are now selected in
`data/match-pools/active-v1.json`; the user deferred map verification. Maps 2–7 still
need authored tactics. Diagnostic acceptance tooling explicitly retains the old pool.
The consolidated remaining work for **all of A–J**, including F7/G3/H5 and armor
calibration gates, is [THROUGH-J-COMPLETION.md](../j/THROUGH-J-COMPLETION.md).


This plan is intended both as a human review document and as a sequence of bounded
AI implementation tasks. Its goal is a complete, replayable BO3 on our own maps,
with the same result when watched live, accelerated, or run headlessly. Economy,
equipment and match state must cause real behavior rather than exist only in reports.

## 1. Starting point and scope

The pre-J foundation is accepted in
[data/calibration/2026-09-22-pre-j/ACCEPTANCE.md](../../data/calibration/2026-09-22-pre-j/ACCEPTANCE.md).
Commit `796a748` is the planning baseline. It has 787 passing Java tests, 41 passing
Python tests and one optional skip. These are baseline evidence, not results for J.

What we already have:

- One-round `Engine`, typed events, cached IGL recommendations, canonical accepted
  tactic inputs, actual graph execution, and content-validated round replay.
- `StandardRound` as the shared assembly path for batch and viewer.
- Physical smoke/flash readiness, restricted observation, and actual plant-derived
  tendency learning demonstrated by `SequenceRunner`.
- A firearm catalog containing prices and purchase sides; round combat still uses
  one shared firearm and supplies `armored=false` to `Combatant`.
- A map editor, the symmetric `control_01`, and the existing authored `Map1`.

What is missing and must not be mistaken for existing infrastructure:

- `MatchSetup` is currently minimal; `MatchState` owns RNG, ticks and events, not
  economy or regulation. Repeated `SequenceRunner` rounds use seed+i.
- `AcceptedInput` identifies a round and **side**, which is insufficient across
  halftime and multiple maps. Round indices currently do not identify a series map.
- `StandardRound` embeds timing/site defaults. `TacticalAi` creates free smoke/flash
  counters each round. `RoundSimulator` reports its shared weapon on firearm events.
- Armor quantity, helmet distinction, kit ownership, per-player equipment persistence,
  buy transactions, score progression and match-level statistics are not integrated.

J covers J1–J6 plus their necessary identity, replay and shared-consumer foundations.
Pressure/Composure receives a separate bounded slice because roadmap §1.8 assigns
its missing match context to J. Manager careers, training, transfers, SQLite and
season simulation stay outside J. No inferred experience progression is introduced.

The editor half of J6 and control-map construction are already done. Do not rebuild
those tools. Original map design and the final “is this fun?” decision remain human
work under the roadmap. AI can validate geometry, produce diagnostics and implement
requested edits; it cannot certify those judgments by checking boxes.

## 2. Implementation contract

Before each slice, the implementing AI must:

1. Read this plan, applicable repository instructions, and the relevant current code.
   Check for changes since the planning baseline rather than assuming names are current.
2. Write a short slice plan: touched files, invariants, failure cases, tests, and the
   concrete observation that would disprove the chosen approach.
3. Review that plan against §14. Resolve technical questions from code and recorded
   decisions. Surface only genuine product choices or missing authorization.
4. Implement one vertical slice; run focused tests, then the appropriate integration
   checks. Document behavior, limitations and evidence before marking it complete.
5. Keep roadmap status honest. A fixture-only implementation, compile success, or a
   manually assembled demo does not establish production integration.

This document does not authorize changes in protected `combat/`, `perception/` or
`ai/` packages by itself. A future implementation request must cover the specific
armor/loadout and buy/pressure behavior changes described here; honor authorization
already given in that session rather than asking repeatedly. Avoid unrelated tuning.

Public APIs require complete Javadocs. Engine stays dependency-free Java. Use JSON
for versioned data; no networking, rendering, wall-clock access or database in engine.

## 3. Decisions and defaults to freeze before behavior work

The values below describe a **proposed simulator ruleset**, not an assertion about
current tournament regulations. J-00 must verify any CS-derived numeric tables against
primary sources, record retrieval dates and source links, and freeze the resulting
snapshot. Do not silently substitute “latest CS” for a reproducible rules version.

| Topic | Proposed decision | Reason / required review |
|---|---|---|
| Regulation | MR12, first to 13; halftime after 12 rounds | Matches the existing MR12 reference cohort. Test early finishes and 12–12 explicitly. |
| Overtime | Repeating MR3 blocks, first to 4 within a block; side swap after 3 | Keep starting money, reset boundaries and starting-side alternation explicit in data. A tied 3–3 starts another block. |
| Safety limit | Configurable maximum rounds/ticks produces an explicit aborted result | Never fabricate a winner or treat an aborted run as a completed sample. Normal rules do not gain a hidden draw cap. |
| Economy | Versioned start money, cap, loss progression, kill/objective/round rewards | Numeric amounts, loser-survival exceptions and reset semantics require a source-backed rule table before J-03. |
| Equipment | Primary, secondary, armor amount, helmet, kit, supported grenades | Active weapon policy must be explicit; a purchased item must affect the simulator. |
| Purchase transfers | Atomic pre-round team purchase allocations, payer and recipient explicit | Team coordination without implementing a ground-item physics system first. No pooled-money shortcut. |
| Ground pickup / post-round combat | Not in initial J baseline | Survival is assessed at the existing terminal round boundary. Declare the approximation in carry/statistics reports; do not claim reference-equivalent saves. |
| Supported utility | Smoke and flash in automatic purchases initially | Fire AI and fire-dependent tactics remain gated by IGL-prework §13.5; do not sell unusable HE/decoy/fire items to bots. |
| Veto | Versioned BO1/BO3/BO5 scripts, explicit actors and side-choice steps | Rules vary. Validate pool size and action count before starting. No unsupported generic tournament claim. |
| Rating | Transparent project rating, versioned formula and component columns | Do not label an invented or incompletely known formula “HLTV rating”. |
| Map knowledge | Neutral default multiplier; no career-based learning invented | Any non-neutral static familiarity input needs a separate explicit mechanic and experiment under roadmap §1.10. |

These are proposed scope decisions, particularly pickups and end-of-round survival.
Record them in `DECISIONS.md` when adopted during implementation, not as already
implemented facts. A ruleset can be deliberately simplified; every simplification
must be visible in its capability metadata and calibration cohorts.

## 4. Ownership, identity and deterministic ordering

### 4.1 One simulation owner

Extend the existing `Engine` through an explicit full-match configuration entry point.
Prefer a new immutable `FullMatchSetup` initially over breaking the many legacy
`MatchSetup` and single-round diagnostic constructors. Keep one execution pipeline:
the full-match path repeatedly assembles rounds using the **same owning Engine**.
Extract lifecycle helpers if needed; do not build a second simulation loop in batch.

For a series, the top-level engine owns one RNG for the entire run, including veto,
all maps and all rounds. This is stricter than one RNG per map and avoids derived-seed
ambiguity. No nested Engine construction or `StandardRound.assemble(setup, seed)` in
production full-match flow. Old round experiments keep their explicit separate mode.

The engine owns the global tick and event stream throughout the series. A map or
round reset never resets global time. Each round records `startTick`; elapsed round
time is `globalTick - startTick`. Existing bomb timers, phase deadlines, reaction
cooldowns, belief ages and utility effects must each be audited for their time domain.

Human waiting advances neither simulation time nor RNG. UI animation clocks never
enter setup or replay. Pre-round transactions and transitions may emit multiple events
at one tick; stable event sequence order is authoritative. Freeze/break screens are
presentation in the first implementation, not artificially simulated waiting ticks.

### 4.2 Stable identity

Introduce persistent `TeamId` and preserve `PlayerId` through every side swap. A
`SideAssignment` maps team to T/CT for the current half. Money, score, profiles and
opponent memory are keyed by team/player, never by current side alone.

Use canonical roster order established in setup; do not resort players on side swap.
Gameplay algorithms that require T-first processing must use an explicit documented
view, without changing identity or underlying player order. Audit bomb-carrier choice,
spawn slot assignment, role slots, footsteps and tie resolution against this rule.

Journal keys include `(mapIndex, roundIndex, phase, teamId, decisionId)`; include the
resolved side as context when useful. Decision IDs are deterministic monotonic IDs,
not UUIDs or timestamps. Simultaneous team barriers commit in canonical team order;
round recommendation draws retain a documented fixed T-then-CT order. Veto is a
sequential turn-taking protocol. Reversing arrival order at a simultaneous barrier
must not change results or accepted-input serialization.

### 4.3 Reset matrix

| State | Next round | Halftime / OT boundary | Next map |
|---|---|---|---|
| Team/player identity, attributes, profiles | Keep | Keep | Keep |
| Health, position, blindness, combat cooldowns, pending comms | Reset | Reset | Reset |
| Per-player beliefs, utility instances/readiness, tactical executor | Rebuild empty | Rebuild empty | Rebuild empty |
| Money, armor, equipment | Apply settlement and survivor carry | Apply the ruleset's explicit reset | Reset to new-map rules |
| Loss state | Update exactly once | Reset according to ruleset | Reset |
| Score | Increment team winner | Keep map totals, track half/OT counters separately | Reset map score; keep series score |
| Observed opponent tendencies | Update once from eligible observations | Keep side-conditioned knowledge; do not relabel it | New map memory; no cross-map zone reuse |
| RNG, global tick, journal and event sequence | Keep | Keep | Keep |

Cash/gear carry only where the reset matrix permits. Dead-player equipment cannot
return through a retained `Player` object. At reset, construct fresh round actors from
persistent state rather than copying arbitrary mutable fields from the previous round.

## 5. Lifecycle and decision protocol

Target transitions:

`CREATED → VETO (series only) → MAP_SETUP → ROUND_PREPARATION → BUY_DECISIONS →
TACTIC_DECISIONS → ROUND_RUNNING → ROUND_SETTLEMENT → next round / MAP_FINISHED →
next map / SERIES_FINISHED`.

Use a small explicit transition table, with guards, input type, events and next state
for every transition. A single-map entry skips veto. Halftime and OT are transitions
between settlement and preparation, not separate consumers that mutate the score.

Buying precedes final tactic selection, so the IGL can see its team's actual inventory.
The buy planner may consider a team's authored style and candidate plans; do not create
a recursive buy↔tactic recommendation loop. Recompute each recommendation at most once
per decision point, cache it, and expose it identically to viewer and batch.

Two-team decisions are validated independently, buffered, then committed atomically.
An invalid or stale submission must change no money, inventory, RNG, journal or events.
A valid first team may remain buffered when the other team is invalid, but its public
state and purchases remain unapplied. Duplicate/late inputs have explicit errors.
Controllers see own money/inventory, public scores and legitimate observations; they
cannot inspect the enemy purchase buffer or future events.

At a terminal round tick, finish the existing deterministic combat/round resolution
order once, emit one round outcome, then settle once. Specify simultaneous deaths,
plant/timeout, defuse/fuse ties, and final-tick reward ordering in fixtures. Preserve
the established defuse-wins-fuse-tie rule. Repeated `advance` calls at an input barrier
cannot skip it; calls after terminal completion cannot produce extra rewards.

## 6. J1 — Economy, equipment and carry

### 6.1 Pure ledger first

Use integer currency and immutable proposed transactions. A rule evaluation produces
ordered ledger entries; a separate validated commit applies them. Each entry contains
team/player, map/round, reason, nominal amount, actual capped delta and resulting balance.
This distinguishes a capped reward from a missing reward.

The rules table must enumerate: start/reset grants, legal prices, money cap, win rewards
by termination reason, loss progression and win recovery, weapon-specific kill rewards,
plant/defuse rewards, planted-loss bonus, surviving-loser exceptions, teamkills/suicides
and bomb/environment deaths. Unsupported event categories must be explicit, not silently
mapped to a normal kill. Prevent multiple rewards for one death across `Kill`/`FireKill`.

Use a round settlement key for exactly-once application. Kills/objectives can accrue
as ordered round facts; purchases remain closed during live play. Specify whether
observable cash changes immediately or only at settlement and keep the event ledger
consistent. Preferred first policy: record awards when triggered, commit spendable
balances in canonical settlement order, since there is no mid-round buying.

Tests cover cap clipping, repeated losses, wins after losses, missing/duplicate facts,
terminal objective ties, overtime resets, and T survivors on timeout. Assert ledger
reconciliation, not only expected final balances.

### 6.2 Equipment must be physical state

Add a single inventory owner used by purchases, combat, throws and carry. Remove the
production free smoke/flash counters from `TacticalAi`; retain explicitly constructed
legacy inventories for round diagnostics. A successful physical throw consumes one
item once; rejected requests consume none. No extra RNG draw for inventory checks.

Wire the shooter's selected weapon into timing, damage, skill category and event
attribution. Add primary/secondary selection with a deterministic documented default
(primary when present, otherwise secondary). Full ammunition, reloads, opportunistic
switching and ground pickups remain separately declared limitations, not hidden J
promises. Existing fixed movement speed remains unless separately changed and measured.

Armor needs amount and helmet coverage, not a boolean that protects every hit forever.
Use the existing hit model's actual granularity; verify hitgroup, armor consumption,
penetration and rounding with source-backed examples before adapting combat APIs.
Do not pretend average damage identifies a head hit if the model does not sample one.
If necessary, make hit resolution return both health and armor damage explicitly.
This is a bounded combat change with focused tests, not a refit of reaction/aim curves.
Kit ownership changes actual defuse duration and is CT-purchase restricted. Survivor
armor, helmet, kit, weapons and unthrown grenades carry as specified; health resets.
Death clears carry. Half/map resets cannot retain a kit or wrong-side free pistol.
Purchase-side restrictions apply to buying, not to ownership of a legitimately carried
weapon. Equipment replacement and armor replenishment prices need explicit validation.

## 7. J2 — Coordinated buying

Implement a deterministic, explainable initial team planner before optimizing it.
Inputs: own balances/carry, side, score/round context, known loss state, role assignments,
profile and legal catalog. Enemy hidden loadouts are not inputs. Output: buy mode,
ordered payer→recipient item transactions, reserve targets and reason codes.

Define modes operationally:

- **Full buy:** reach a ruleset-defined viable team package where affordable.
- **Force:** spend more aggressively despite inability to reach that package.
- **Eco:** preserve a specified next-round budget, allowing bounded cheap purchases.
- **Save:** retain existing gear and spend minimally at this buy barrier. This is not
  a new in-round retreat action; add such behavior only in a separately reviewed slice.

Enumerate a bounded set of legal team packages rather than searching all combinations.
Rank by affordability and explicit policy scores; ties break by stable package/item/
player IDs. Prioritize the assigned AWPer for affordable sniper allocation, without
creating money or guaranteeing a sniper every round. Define armor/kit/utility priorities
and reserve logic in versioned policy data. One player cannot fund purchases from
another player's balance. Gift transactions must record the actual payer.

Expose both accept-recommendation and validated explicit allocation decisions. Journal
the resolved purchases as well as their origin so replay cannot depend on a later
planner implementation. Return readable reasons such as insufficient team package,
reserve for next round, existing survivor rifle, or designated sniper priority.

Acceptance needs fixtures for pistol start, unequal money, saved rifle, depleted armor,
one affordable sniper, side-restricted items, carry limits and unaffordable overrides.
Production integration must show distinct legal buy modes across a losing/winning
sequence. Do not assert that a richer buy always wins a stochastic round.

## 8. J3 — Regulation, sides, overtime and IGL continuity

Track team scores separately from side scores and OT-block counters. Test regulation
13–0, 13–11, 12–12, overtime 4–0, 4–2, 3–3 continuation, repeated OT and early stopping.
The exact starting-side schedule for successive OT blocks belongs in the frozen rules.
Every next round receives side-correct spawn slots, pistol defaults, legal purchase
choices and appropriate role/plan libraries. Roster identity and IGL designation stay
with the team, never with T or CT. Validate both sides' tactics for every selected map
before running the series; missing plans fail clearly or use an explicit configured
fallback, not a silent plan from a different map.

Move the observed-tendency update seam into the full-match boundary. Consume actual
eligible observations, never commanded intent or an omniscient event scan disguised
as team knowledge. Keep knowledge keyed by opponent/map/observed side. A CT→T swap
must not convert an opponent's attacking-site frequency into defensive-site knowledge.
Use `SequenceRunner` as experimental evidence and reusable reducers, not as the match
owner. Add actual-production tests across halftime and into a second map.

## 9. J4 — Series and veto

Represent a series format, ordered map pool and typed veto script in setup. Validate
unique maps, legal actions, number of picks, final decider, side-choice ownership and
enough maps for BO1/BO3/BO5 before accepting the first input. For a seven-map pool,
test explicit complete scripts for each format; smaller custom pools require their
own valid script, not implicit repeated maps.

For a proposed seven-map pool, freeze these baseline scripts (A/B are persistent
team identities, with first actor declared in setup):

- BO1: A ban, B ban, A ban, B ban, A ban, B ban; remaining map is played.
- BO3: A ban, B ban, A pick, B pick, A ban, B ban; remaining map is the decider.
- BO5: A ban, B ban, A pick, B pick, A pick, B pick; remaining map is the decider.

For picked maps, the non-picking team chooses its starting side. For an unpicked
remaining map, the setup declares the side-choice team, with a deterministic default
of B; this is a transparent simulator convention, not a tournament-rule claim. Validate
that every played map has exactly one starting-side assignment. An alternative verified
ruleset may replace these scripts without changing lifecycle code.

A deterministic baseline veto controller uses declared static map preferences and
stable tie breaks. It does not invent team training history. Human choices pass through
the same validation/journal. Stop BO3 at two map wins and BO5 at three. Unplayed maps
have no simulated statistics or consumed gameplay RNG. Each played map resets map-local
money/equipment/tendencies while retaining series identity and score.

The roadmap's BO3 wording does not license quietly replaying one map three times as
full veto acceptance. Automated tests may use distinct fixture maps. Product completion
requires a human-approved playable pool appropriate to the supported veto script.

## 10. J5 — Statistics and replay

### 10.1 Statistics are reducers, not gameplay authority

Provide explicit round/map/series boundaries and stable identities in the event
contract. Add purchase/ledger, equipment, side-change and terminal events as needed;
update every exhaustive switch, exporter and formatter in the same slice.

| Metric | Contract to settle and test |
|---|---|
| K/D/A | Enemy kills, teamkills, suicides and assists separate; assist window and damage/flash thresholds versioned. |
| ADR / utility damage | Actual health removed, capped by pre-hit health; enemy/friendly and firearm/fire separate; denominator is rounds actually played. |
| Multi-kills | Enemy kills by one player in one round; histogram plus counts; no duplicated terminal death. |
| Clutches | Register first eligible lone-survivor state against living opponents; define simultaneous 1v1 and objective wins; report attempts and wins by 1vN. |
| Trades | Preserve or version the actual existing trade definition; do not relabel it as a richer causal pairing. |
| Survival / saves | Survivor at simulator round boundary; distinguish from post-round survival that we do not model. |
| Economy | Start balance, spend, carried/bought equipment value, reasoned awards and end balance. |
| Rating | Publish formula, coefficients, normalization cohort and missing-value policy; expose components. No proprietary equivalence claim. |

Proposed first rating: `project-rating-v1 = 0.40*(KPR/0.70) +
0.35*(ADR/75.0) + 0.25*(survivedRounds/roundsPlayed/0.30)`. These weights and reference
values are explicit simulator design choices, not fitted professional coefficients.
A value of 1 means the stated reference performance, not a percentile. Use enemy kills
and enemy health damage only; zero rounds yields unavailable, not zero or NaN. No
clipping or hidden map averaging. Calculate from accumulated numerators at each scope.
Clutches, assists and multi-kills remain visible components of the statistics report,
without arbitrary extra bonuses in this first scalar. Review and freeze this proposed
formula in J-00; any later fitted formula gets a new version and independent validation.
Keep raw metrics usable without the scalar. Exclude aborted maps from completed-match aggregates and
retain an explicit failure table. Never average map percentages to get a series rate;
aggregate numerators and denominators. Version export schema and comparability metadata.

Smoke/flash and zero utility-damage rounds are valid. Fire metrics must become correct
before reporting fire support or enabling fire purchases/AI. Keep HE/decoy unsupported
until their effects exist. Add synthetic event-stream reducer fixtures and reconcile
Java output against the neutral analysis adapter on the same complete streams.

### 10.2 Full replay is not concatenated round replays

Introduce a new full-match replay schema with engine/rules/policy versions, seed,
canonical roster and stable IDs, map-pool content, all selected map and tactic content,
weapon/equipment/economy definitions, weights, and the complete accepted-input journal.
Fingerprint actual canonical content, including veto/buy/pressure policies, not just
revision strings. Replay reconstructs the same RNG consumption and verifies its final
canonical event hash. Do not store frames as the replay source of truth.

Preserve round schema 2 as an explicitly supported legacy mode or reject it with a
clear migration message; never reinterpret it as a complete match. Full-match replay
must validate duplicate/missing/stale inputs, illegal phases, unknown IDs, tampered
same-revision content and truncated files. A schema version alone cannot promise
compatibility across changed engine logic. State the supported engine-version policy.

Save only complete accepted barriers in the journal. If a user saves while waiting,
record a replayable accepted prefix and its pending phase, not a half-committed purchase.
A prefix is resumable only through replaying that prefix; persistent mid-tick snapshots
are outside this baseline.

## 11. Pressure, Composure and J6 product integration

Pressure/Composure is isolated from economy acceptance to prevent unexplained coupled
balance changes. First expose immutable score/OT/matchpoint context to the existing
pressure calculation. Define a bounded pressure function from available facts only.
Then add Composure as the slope of the existing pressure noise term, preserving
Consistency as the baseline intercept (roadmap §1.8). No second independent noise roll.

Specify the neutral default for older rosters/replays and test identical zero-pressure
behavior across Composure values. At fixed pressure and Consistency, verify the intended
noise-scale ordering before measuring performance. Do not infer universal monotonic
win rates from that mechanical test. Tournament stakes default neutral; derived career
experience waits for real manager history. Version changed attribute serialization.

Viewer and batch must use the same Engine, recommendation cache, validators and
accepted inputs. Viewer displays series/map/round score, current sides, own money and
loadouts, buy explanations, tactic choices and final stats. Keep opponent hidden state
out of player decision screens; clearly separate any omniscient debug overlay.
Fast-forward stops at the same human decisions; automatic mode accepts cached choices.
Reset reconstructs from original setup/seed; replay reconstructs accepted overrides.
No “Next Round” button may create a new RNG or independent Engine in full-match mode.

For J6, validate authored maps with the real loader, five spawns per side, reachable
sites, route alternatives and tactical-library coverage. Report route/rotation timing
and encounter distributions. Symmetry validates the control geometry; it does not
prove 50% gameplay win rate or fun. Preserve `arena_01` as the old fixture. Ask for human
map/play-feel review only with playable maps and reviewable evidence available.

## 12. Implementation slices and exit criteria

Identifiers below are execution slices; they do not replace roadmap J1–J6 numbering.
Do these in order unless a documented dependency permits a change. No whole-J rewrite.

| Slice | Deliverable / likely code area | Exit evidence |
|---|---|---|
| J-00 | Freeze rule tables, equipment scope, veto scripts, rating definition and reset matrix; docs/data only | Every numeric rule has provenance or is labeled a simulator choice; unresolved choices named, not guessed in code. |
| J-01 | Stable teams, full setup, context/event/journal keys; `core`, setup codecs | Identity survives side swaps; canonical encoding independent of map insertion order; legacy round tests pass. |
| J-02 | Repeated-round lifecycle with one RNG/clock, fixed diagnostic loadouts; `Engine`, `StandardRound`, `RoundState` | Two real rounds, clean transient reset, no reseeding; barrier/pacing parity and observed-memory update tests. This is not yet regulation acceptance. |
| J-03 | Pure economy settlement and purchase validation, catalog extensions | Hand-worked multi-round ledgers agree, caps/rewards/reset/invalid-input cases pass; no partial purchase mutations. |
| J-04 | Physical per-player loadouts, armor, kits and grenade inventory | Mixed weapons and armor affect actual hits; kit affects defuse; survivor carry/death loss verified; event weapon is correct. |
| J-05 | Buy planner and accepted allocations before tactics | Full/force/eco/save fixtures, AWPer priority, team gift accounting, real engine purchases and no free utility. |
| J-06 | Regulation/halftime/OT and side-conditioned IGL memory | Score truth tables, fresh players with persistent identities, money/reset tables and repeated OT production integration pass. |
| J-07 | Series/veto and multiple maps | BO1/3/5 scripts, early series termination, map resets, human override journal and missing-map validation pass. |
| J-08 | Full replay and event-derived stats/export | Complete and prefix replay parity, tamper rejection, synthetic statistical fixtures, ledger reconciliation and neutral-export parity. Build serializers incrementally in earlier slices; do not defer identity design until here. |
| J-09 | Bounded pressure/Composure integration | Neutral compatibility, independent Consistency/Composure mechanics and declared held-out pressure experiment. |
| J-10 | Viewer/batch full-match flows and J6 map validation | Actual desktop buy/tactic/veto dialogs, auto mode, reset/replay and all pacing modes agree with headless output. |
| J-11 | Full acceptance campaign, docs and human play review | §13 gates complete; remaining calibration limits visible; human owns map/fun verdict. |

Start the next implementation session with J-00 and the J-01 design review. Do not
begin by extending `SequenceRunner`, writing UI screens, or launching a weight search.
After each slice, update this table with completion date, evidence paths and limitations.
Initial progress (2026-09-24):

- **J-00 complete as a design snapshot:** `data/match-rules/simulator-mr12-v1.json`
  and its README freeze the adopted rules, source limits and exact settlement/reset
  semantics. They are not an executable rules loader. Values without verified primary
  provenance are explicitly simulator choices, not current-CS2 claims.
- **J-01 foundation complete:** stable team/roster identity, side assignment, lifecycle
  format, validated setup and content-checked canonical setup manifest; contextual
  round boundaries and team-keyed accepted tactic inputs now wired into J-02.
  Buy/veto journal types follow their actual phases; full replay remains J-08.
- **J-02 diagnostic slice implemented:** the existing Engine can run a declared
  number of fixed-side/fixed-loadout rounds with one RNG/global clock, clean transient
  reset, actual observed-plant learning, context-validated inputs and explicit abort.
  The global/evidence versus elapsed-round clock defect is fixed. Details and checks:
  `docs/j/J-02-review.md`. This does not implement score, money, sides or series.
- **J-03 domain slice implemented:** strict typed economy/equipment rules, actual-content
  hashes, immutable integer ledger, validated complete settlement facts, atomic two-team
  purchase batches, bounded carry and explicit reset transitions. Review and arithmetic
  examples: `docs/j/J-03-review.md`. These are pure domain operations, not live buying.
- **Rules correction:** v2 supersedes v1 for new runs: planted-and-defused T losses
  award 600 per player, backed by Valve’s May 23, 2024 notes. v1 remains historical.
- **J-04 mechanics implemented:** Engine-owned buy barriers, physical per-player
  weapons, finite armor, kits, owned smoke/flash consumption, actual objective attribution
  and settlement/carry across fixed-side rounds. See `docs/j/J-04-review.md`. The armor
  formula is an explicit simulator approximation; primary-evidence calibration remains open.
- **J-05 buy-planner slice implemented:** a deterministic, versioned-policy buy planner
  (full/force/eco/save, AWPer sniper priority with single-payer team gift, side/capacity
  legality) computes cached per-team recommendations at each buy barrier; a new
  `BuyDecision` protocol (`AcceptBuyRecommendation`/`ExplicitPurchases`) commits either
  through the existing engine-owned ledger barrier, journaled with its origin. Review,
  critique and evidence: `docs/j/J-05-review.md`.
- **J-06 regulation/halftime/overtime slice implemented:** a new score-driven
  `Engine.regulationRounds` runs a single map through early-stop regulation, halftime
  side swaps, repeated overtime blocks (correct swap-vs-retain boundaries per the frozen
  `overtimeFirstSide`/`nextOvertimeFirstSide` policy) and an explicit safety abort,
  instead of a caller-supplied round count. Opponent site-commitment memory is now
  keyed per persistent team, fixing a real cross-team contamination bug a side swap
  would otherwise cause. Review, critique log (including two scripting approaches that
  looked reliable on one seed and failed on others before the final one held up across
  seven) and evidence: `docs/j/J-06-review.md`.
- **J-07 series/veto slice implemented:** a new `Engine.series` drives the frozen
  BO1/BO3/BO5 veto scripts (`VetoRules`, `VetoPlanner` baseline controller, an
  accept-or-override decision protocol mirroring J-05's buy barrier) and then plays
  each selected map through J-06's regulation lifecycle unchanged, all on one owning
  Engine/RNG. Verified against a placeholder seven-map pool (identical geometry,
  distinct `MapId`s), since a real seven-map pool does not exist yet — flagged in
  roadmap.md; real map authorship remains human "S" work. One real bug (`isFinished()`
  briefly misreporting "done" in the gap between veto resolving and the first map
  initializing) was found and fixed during implementation, not merely diagnosed.
  Review, critique log and evidence: `docs/j/J-07-review.md`.
- **J-08 full replay and statistics slice implemented:** a new `FullMatchReplay`
  (`engine.replay`) encodes/decodes/replays a series-lifecycle engine's seed, content
  fingerprints and all four accepted-input journals, driving a fresh `Engine.series`
  to a byte-identical canonical event hash (decisive or aborted outcome alike) and
  rejecting tampered content via the engine's own live validation. A new
  `MatchStatistics` (`batch`) and `RatingRules` (`engine.core`) reduce the existing J
  event/journal contract into K/D/A, ADR, multi-kills, trades, survival, clutches and
  economy totals plus the published project rating — distinct from, and not a
  replacement for, the pre-J `Statistics` reducer. One real bug
  (`advanceToNextDecisionPoint()` throwing instead of reporting "now finished" right
  after the match's very last round) was found and fixed during implementation, the
  same bug *class* as J-07's `isFinished()` fix but in the replay driver this time.
  Neutral Python-adapter reconciliation was deferred in this slice and is now closed
  by the J-11 independent raw-event checks below. Original review, critique log and
  evidence: `docs/j/J-08-review.md`.
- **J-09 bounded pressure/Composure implemented:** immutable round score/OT/map-point
  context reaches actual tactical score noise; Composure controls its slope while
  Consistency retains the baseline and no extra RNG draw is introduced. Legacy roster
  schema 1 defaults to 50; roster schema 2 explicitly carries Composure. Replay behavior
  changes are versioned (round 3, series/manifest 2) and older replays require their
  pinned engine. Mechanical tests and a predeclared paired held-out mechanism pilot
  are documented in `docs/j/J-09-review.md`; coefficients remain uncalibrated.
- **J-10 consumer integration and map diagnostics implemented (2026-09-25):** shared
  paced session, full-series CLI/exports and desktop veto/side/buy/tactic flows,
  own-team projections, auto/reset/complete and prefix replay. 886 Java tests and
  actual desktop checks pass; retained BO3/BO5 replay evidence is in
  `data/calibration/2026-09-25-j10/`. See `docs/j/J-10-review.md`.
  J6 acceptance remains open: seven diagnostic slots repeat two geometries; neither
  has an authored T B-site execute, and human map/fun review has not occurred.
- **J-11 map-independent technical work implemented and locally validated (2026-09-25):**
  independent raw-event Python reconciliation closes the J-08 adapter gap; untouched
  twins, rejected-input atomicity, opposite team arrival, zero-round abort export,
  replay provenance and serial/parallel/replay equality are checked. The frozen
  20-BO3 cohort completed 1,289 rounds (105 OT), with zero aborts and every metric,
  ledger and score reconciled. 888 Java tests, 49 passing Python tests plus one
  optional skip, and all three desktop checks pass. Evidence:
  `docs/j/J-11-review.md`, `data/calibration/2026-09-25-j11/`.
  **Still open:** actual Linux/Windows/macOS CI comparison (wired, only Mac observed),
  authored-pool acceptance, human map/play-feel review and map-dependent policy,
  pressure and G/H5 confirmation campaigns. The user is building the maps separately.
  Whole-J completion and manager work remain gated.

## 13. Verification and final acceptance

### Correctness gates

- Focused state-machine tests cover every legal transition and rejection edge. Use
  small rule fixtures for exhaustive score progression; also test the real ruleset.
- Test failed inputs by snapshotting state, journal, event hash and RNG progression
  against an untouched twin engine. “Exception thrown” alone is insufficient.
- Compare stepped, bulk-drained, paused, auto-accepted and explicit-equivalent runs.
  Reversing team submission arrival order must preserve canonical events and replay.
- Replay a real multi-map run with at least one buy, tactic and veto override; include
  halftime, an OT fixture and carry/reset cases. Include second-round timer/readiness
  checks so a global/local tick bug cannot hide in first-round tests.
- Run determinism fixtures on the existing Linux/Windows/macOS CI matrix using pinned
  content and canonical serialization. Compare hashes across OS jobs; identical hashes
  within one OS alone do not establish the cross-platform requirement.
- Run Java tests and engine/batch/viewer Javadocs, Python reducer tests, and actual
  desktop smoke tasks appropriate to the changed flows. Preserve and explain skips.
- Verify serial versus parallel **independent series**. Never parallelize rounds/maps
  within one series or derive per-round seeds for convenience.

### Measurements, planned before running

First run a small smoke cohort (20 complete series per available map-pool scenario)
to find crashes, hangs, invalid budgets and replay differences. This is not calibration.
Freeze executable/data hashes before larger runs; never replace jars in a running cohort.

For behavioral acceptance, predeclare separate fresh seed ranges and explicit sample
units in a new J protocol. Proposed starting budgets: 500 independent matches per
map/economy-policy arm, 200 independent BO3s for lifecycle/performance coverage, and
1,000 paired matches per pressure comparison. Adjust sample sizes through a documented
precision/power review before viewing treatment outcomes, not until a desired result
appears. Treat rounds within a match and maps within a series as dependent observations.

Report distributions of buys, team spend, saved gear, loss recoveries, length, overtime,
side wins, plants, armor-conditioned damage, utility use and pressure contexts. Pair
arms by seed/setup, compute uncertainty at the independent match/series level, and
retain null/adverse results. RNG draw divergence means pairing does not guarantee
identical downstream encounters; document that limitation.

Repeat G/H5 with J-appropriate cohorts and held-out validation/confirmation ranges.
Do not compare all full-match rounds to the old full-buy reference cohort. Filter by
actual armor/loadout/side/regulation/OT capability. Custom geometry remains a limitation.
No balance promotion is required to declare lifecycle correctness; failed fits remain
failed fits. Full professional realism is a separate claim requiring its own evidence.

### Definition of done

J is complete only when a full BO3 on the approved custom map pool runs through the
same production engine in batch and viewer, including legal purchases, survivor carry,
side swaps and supported OT; replaying the accepted input sequence gives identical
canonical events; score, money and statistics reconcile; all capability limits are
documented; and the human map/play-feel review has occurred. BO1/BO5 and invalid-veto
paths must also have automated coverage. Technical readiness and human acceptance are
recorded separately. Do not start manager work automatically when tests turn green.

## 14. Critical review of this plan

This section records review conclusions and resulting changes, rather than treating
a first draft as already safe.

### Pass 1 — Architecture: how could apparently working code be wrong?

| Challenge | Failure that a happy-path demo could hide | Revision incorporated above |
|---|---|---|
| Wrap the existing sequence runner? | Reseeding each round; clock restarts; replay is not one match | Engine-owned repeated assembly and explicit global/elapsed clocks. |
| Key teams by T/CT? | Halftime transfers cash, stats or tendencies to the opponent | Stable team identity plus side assignment and reset matrix. |
| Add only prices and a buy screen? | Combat still uses one rifle; AI gets free grenades | Physical inventory ownership and per-shooter combat/event integration before buy acceptance. |
| Journal just plan IDs and round number? | Same IDs mean different content/map/phase; wrong decision replayed | Full context keys, content hashes and resolved buy transactions. |
| Let controllers make recommendation draws? | Pacing and repeated UI reads change RNG state | Engine computes once, caches, and commits in fixed order. |

### Pass 2 — Rules and measurement: what claims would overreach?

| Challenge | Risk | Revision incorporated above |
|---|---|---|
| Use remembered current CS economy values? | Unverified tables become permanent code | Source-verification gate; frozen simulator ruleset and explicit exceptions. |
| Treat armor as true/false? | Helmets and depletion wrong; calibration filters misleading | Hit-model audit, quantity/coverage contract and controlled fixtures. |
| Call a pre-round no-buy “saving”? | Confuses purchase policy with in-round retreat and post-round survival | Separate definitions and explicit absent post-round combat/pickups. |
| Ship every catalog grenade? | Purchases consume money for effects/AI/export we do not support | Capability-gated buy catalog, retain fire follow-up gate. |
| Report thousands of rounds as independent? | False precision from economy and learning correlation | Match/series sample unit and paired cluster-level analysis. |
| Call our scalar a professional rating? | Misleading metric without known formula | Project rating with published formula and raw components. |

### Pass 3 — Scope and execution: can an AI actually finish this safely?

The first decomposition risk was doing J1 and J2 before deciding identities and round
ownership. J-01/J-02 now provide the minimum lifecycle seam before economic behavior.
The opposite risk was designing a generic tournament framework: this plan limits the
protocol to versioned BO1/3/5 scripts and explicit rules, without scheduling a world.

A second risk was counting editor completion as map completion. Existing tools are
reused, while playable-pool and fun acceptance remain explicit human gates. Automated
fixtures can unblock mechanics but cannot substitute for that review.

A third risk was making pressure, grenade AI, movement realism and economy one balance
change. Composure is isolated; fire/hazard integration stays gated; movement and ammo
limitations remain visible. Each later expansion needs its own mechanism and evidence.

Before closing any slice, ask: could this pass because the test built state directly
instead of exercising production? Could an invalid input consume RNG? Could the second
round differ solely because an absolute tick was read as elapsed time? Could a side
swap misattribute money or knowledge? Could a statistic be correct only because both
producer and test copied the same wrong formula? Add independent examples or production
integration checks where these answers expose a real gap; avoid redundant test volume.

## 15. Deliverables and documentation locations

- `J-prework.md`: execution status and changes to this plan.
- `roadmap.md`: concise J progress and links; no premature completion checkmarks.
- `DECISIONS.md`: adopted ownership, rule simplifications and API/replay decisions.
- Proposed `data/match-rules/` and associated source notes: frozen rules/policy inputs.
- `batch/README.md`, root README and viewer usage: actual supported full-match flows.
- New dated `data/calibration/...-j/`: protocol, frozen manifests, results and acceptance.
  Large raw streams remain generated artifacts under the repository's existing policy.

Record the exact commands and hashes with acceptance evidence. Do not claim a planned
check passed, a proposed default was approved, or a human review occurred until it did.
