# What remains before roadmap A–J can be called complete

Status: 2026-09-25. This is the consolidated closure checklist for **everything through
Block J, including J**, not just J-11. `roadmap.md` remains authoritative. Completed
implementation and successful diagnostic runs do not close unmet behavioral or human
acceptance criteria. No acceptance criterion is waived by this document.

## Current baseline

J-01–J-10 mechanics and J-11's local technical checks are implemented. The last full
validation before active-pool selection passed 888 Java tests, 49 Python tests (one
optional dependency skip) and three real desktop checks. Twenty diagnostic BO3s
completed 1,289 rounds, with identical serial/parallel/replay hashes and independent
statistics/ledger/score reconciliation. The neutral J-series reducer gap is closed.
Replay provenance, malformed immediate replay rejection and zero-round abort reporting
are fixed. See [J-11 review](J-11-review.md) and its retained evidence.

**Stale as of gate 2 (2026-09-26):** the diagnostic pool's specific hash/round-count/
winner evidence above no longer reproduces under current code, and is not expected to
again. Gate 2 Phase 5 (`10e056e`, "a dead designated IGL keeps receiving relayed
reports") added a new RNG draw that fires whenever a relay reaches a dead designated
IGL — conditional, but common, since an IGL dying mid-round is the ordinary case in a
CS-style round, not an edge case. Roadmap 1.1's own rule ("changing consumption order
shifts the entire downstream stream") means this single, intentional change shifts
every later round's RNG sequence for any match where it fires, which for the diagnostic
pool is effectively every match — all 20 of its BO3 series diverge from this baseline's
recorded hashes, confirmed by a direct before/after re-run (gate 2 plan, Task 25).
**What still holds**: this is a deterministic shift, not new non-determinism — the same
seed on the same (current) code still reproduces identically, and serial/parallel/
replay/pacing-mode consistency for the *current* code was re-validated as part of the
same Task 25 follow-up (`c4c2f4b`; four previously-passing `batch` tests that hardcoded
specific seeds/round-count margins had to be re-tuned, without weakening what any of
them verify, once their fixed seeds' behavior legitimately changed). **What does not
hold**: this document's own recorded hash/round-count numbers above, which describe a
pre-gate-2 code snapshot and should not be treated as a regression target for any
future diagnostic-pool run. Re-run `--config diagnostic` and record fresh numbers here
if this baseline needs to be current again; do not silently update the numbers above
without noting the code version they were captured against, or a future reader will
assume old and new hashes are directly comparable when they are not.

**Active pool now means `Map1.json` through `Map7.json`, in that order**, configured in
[`active-v1.json`](../../data/match-pools/active-v1.json). CLI and desktop default to it.
These are the user's maps; **reviewed and approved for freeze on 2026-09-25** — see
gate 1 below for the human sign-off, per-map hashes and known limitations. Their
editor IDs currently read `untitled`; explicit pool IDs Map1–Map7 remap loaded copies
without rewriting authored files. Map1 retains its existing six tactics; Maps 2–7 have
empty tactic lists awaiting map-specific authoring. Empty lists are not an assertion of
tactical completeness (gate 2, still open). Ordinary runtime validation remains enabled.

The old diagnostic pool is retained explicitly via `--config diagnostic` and for
regression/CI acceptance tooling. None of its geometry, gameplay or hash evidence is
retroactively attributed to the new active pool.

## Required closure work, in dependency order

### 1. Review and freeze the active maps (J6) — CLOSED 2026-09-25

Owner: user for map design/play feel; implementation agent for requested mechanical
checks and repairs.

- [x] Review Map1–Map7 in the editor and real loader: at least five usable spawn cells
  per side, both sites, connected required cells, intended sightlines and collision.
- [x] Check assigned-spawn→site travel, A↔B rotations, meaningful route alternatives,
  first-contact timing and encounter locations. A midpoint-avoidance probe alone is
  not proof of useful alternative routes or enjoyable play.
- [x] Confirm stable pool IDs, distinct geometry and intentional zone/objective names.
  Resolve launch-time validation errors before the pool is considered runnable.
- [x] Freeze the reviewed map content and pool configuration for subsequent campaigns;
  any later geometry/tactic change invalidates the affected behavioral acceptance.

Exit evidence: dated per-map report, hashes, known limitations and explicit human map
approval. Existence of seven files and selection as the active pool do not satisfy it.

**Human map approval (2026-09-25):** user reviewed Map1–Map7 in the editor and real
loader — spawns/sites/connectivity, sightlines and collision, assigned-spawn→site
travel, A↔B rotations and route alternatives, and pool ID/geometry/zone-naming
stability — and approved all seven for freeze. No known limitations were flagged.

Per-map content hashes (SHA-256) at freeze, `data/maps/`:

| Map | SHA-256 |
| --- | --- |
| Map1.json | `6fa5b4bb66d4d9176276835a3e7801e34553ddc41f9281d1702ee393455c277e` |
| Map2.json | `82f2938d9ef510d398afc81c51f4076a7c804e779f4d78b9bd7e36d7b6b166fb` |
| Map3.json | `e9c039cb8aa2b701dc862e14901a5d6c79de6aa00e6d4ec72759d7a568813c36` |
| Map4.json | `e34bbd9a2712e4e8bf6bfc135a001c2de30f6f134cc0fc09db5fb574d5ae9afb` |
| Map5.json | `1b68bb77209b96e1a9db70552ae5a74f6354108269bde9573c6c951889e61cbf` |
| Map6.json | `2836e13d602069eb5cf07b7432c1c2ff7ace07fe675d2d101f6ce2c8a69650f9` |
| Map7.json | `1e973fa459fd977a690b37c1e68726b47979927bfa1a3362ca7382f6dc7edc81` |

Content is now frozen for subsequent campaigns: any later geometry/tactic change to
these files invalidates the affected behavioral acceptance and requires re-review.

### 2. Author and validate the tactical library (I + J6)

- [ ] Author map-specific T/CT plans for Maps 2–7 and review Map1's plans against its
  intended geometry. Do not copy another map's tactical objectives blindly.
- [ ] Provide actual T executes for **both A and B**, sensible defaults, CT defenses,
  rotations/retake behavior and bounded fallbacks; Map1's existing library lacks a
  T B-site execute. Validate roles, zone references, phase conditions and timing.
- [ ] Check dead-caller, interrupted/dead-slot, unreachable-objective and utility
  readiness fallbacks; no indefinite waits or dependencies on unsupported equipment.
- [ ] Observe the authored plans on the active maps. Preserve failed/poor plans as
  failures to fix, not as evidence that the underlying IGL mechanics were accepted.

Exit evidence: real-loader/phase-plan validation plus readable round logs and actual
playback for each map/site/side. Plans that load but never plant or release utility
are not sufficient coverage.

A dense, sampled T/CT contact-timing field now exists per map
(`data/maps/analysis/dense-contact/*.dense-contact-field.json`, regenerate via
`:tools:regenerateDenseContactField`) as raw research data for a future
facing-integration follow-up. Wiring this data into `engine.core.KnowledgeBasedFacing`
(per `FACING-prework.md`) is not done and is not part of gate 2's own exit evidence.

### 3. Close remaining rule/effect evidence gates (D6/H/J)

- [ ] Resolve J-04's armor gate with controlled primary evidence for coverage,
  penetration and depletion, then validate the simulator's expected-damage model
  against the declared approximation. Its arithmetic tests alone do not establish
  exact CS equivalence. If retaining an approximation, obtain an explicit scope/DoD
  decision and record it; do not silently mark the original evidence gate complete.
- [ ] Complete the applicable controlled grenade-effect work from
  [`IGL-prework.md` §13.5](../../IGL-prework.md): conditional LOS, facing, distance,
  overlap and effective exposure, separate from aggregate win-rate fitting.
- [ ] Revisit D6 capability flags after J: unlock only metrics supported by actual
  armor/loadout/economy/lifecycle data. Extend the shared demo/simulator comparison
  path for the J-appropriate reference cohort. The new independent J reducer proves
  simulator metric consistency, not comparability with every professional metric.

Unsupported shot counts, discrete hitgroups, movement states or fire capabilities
must remain N/A rather than invented zeroes or fitted-away gaps.

### 4. Run post-J behavioral acceptance (F7/G3/H5/I/J9–J11)

The earlier measurement passes are complete, but **F7/G3/H5 distribution acceptance
was not achieved**. Read `BALANCE.md`, the pre-J acceptance report and the J-09 pilot
before designing new experiments; retain their adverse/null findings.

- [ ] Predeclare frozen content, policies, fresh training/validation/confirmation seed
  ranges, independent sample units, primary metrics and acceptance/precision rules.
  J-prework §13 proposes 500 matches per map/policy arm, 200 BO3s and 1,000 paired
  pressure comparisons. Adjust those budgets through a documented precision review
  **before** observing treatment outcomes, not until a favorable result appears.
- [ ] Repeat applicable attribute/role/IGL/utility sweeps with actual J equipment,
  economy and lifecycle. Include Composure's pressure-dependent effect independently
  from Consistency. Investigate adverse Consistency/Communication/Discipline contexts;
  adherence does not promise universally higher win rate.
- [ ] Compare capability-matched demo/reference cohorts: actual loadout, armor, side,
  regulation/OT and equipment support. Never compare all economic rounds to the old
  full-buy cohort or claim custom geometry reproduces Mirage.
- [ ] Report buys, spending, survivor equipment, loss recovery, duration, OT, side
  wins, plants/defuses, armor-conditioned damage, utility effects and pressure contexts.
  Distinguish useful utility/exposure from raw throw counts or same-zone overlap.
- [ ] Review sparse/adverse outcomes, including the diagnostic cohort's two defuses
  among 467 plants. Determine whether map, plan, observation or execution changes
  are needed before promoting parameters; this result alone does not identify cause.
- [ ] Run held-out confirmation, retain every candidate and uncertainty at the
  independent match/series level, and update `BALANCE.md` with the decision.
- [ ] Read at least 20 suitably sampled round logs for F's plausibility DoD and inspect
  visible role/disposition/style differences on the intended maps.

Exit evidence: declared gates actually pass, or the user explicitly revises the
relevant scope/DoD. A completed experiment, rejected weight candidate or unresolved
fit is not a checked-off F7/G3/H5 acceptance. No professional-realism claim follows
from deterministic replay or agreement between Java and Python.

### 5. Finish technical acceptance on the final content (A/D/J11)

- [ ] Observe real Linux, Windows and macOS CI artifacts and the downstream comparison
  job. It is configured; only local macOS has been observed so far. All three actual
  OS results must agree; synthetic comparator tests do not substitute.
- [ ] Run a fresh 20-series smoke on the reviewed **active** pool, followed by the
  separately declared lifecycle/performance cohort. Freeze executable/content hashes;
  require no unexplained crashes, hangs, illegal purchases or silent aborts.
- [ ] Reconcile event/input hashes across serial, parallel independent-series, paced,
  automatic, override and replay modes; reconcile stats, score and signed economy in
  the independent Python reducer. Preserve failures and aborted results explicitly.
- [ ] Exercise BO1/BO3/BO5, veto/side overrides, buys/tactics, survivor carry, new-map
  resets, halftime, OT and prefix/resume on the final content. Controlled OT fixtures
  remain necessary even when naturally occurring OT is sparse.
- [ ] Run final Java/Python/Javadocs and actual desktop checks; explain optional skips
  and legacy warnings. Record source/build/inputs, commands and exact results.
- [ ] Re-measure D's performance claim with the full-match unit. The historical
  “10,000 rounds in under five minutes” result is not a 10,000-match benchmark. Record
  a real match benchmark or explicitly resolve the roadmap's round/match scope first.

### 6. Human review and final sign-off (F/H/I/J)

- [ ] Demonstrate a full BO3 on the approved active pool in both viewer and batch,
  including legal purchases, carry, side swaps, supported OT and identical replay.
- [ ] Human reviews map/play feel, readable actions, utility before executes, CT-anchor
  defensive utility and tactical/style behavior. Record concrete failures and fixes.
- [ ] Update this checklist, `roadmap.md`, J-prework and balance reports with evidence
  links. Separate accepted approximations, conditional future capabilities and still
  unmet DoDs. Only then label A–J complete within the explicitly accepted scope.

## Conditional capabilities: keep gated, do not silently expand J

The following are retained scope boundaries, not a reason to invent new requirements
or enable unvalidated mechanics while closing the current J implementation:

- Molotov/incendiary purchasing or AI and fire-dependent tactics require full production
  fire-statistics/neutral-export parity and hazard-aware routing first. J's Python
  reducer handles fire records; that alone does not enable the whole fire stack.
- The unused legacy `engine.combat.Trade` API requires its H1b smoke-aware expectation
  work **before reuse**, not merely because J is being signed off.
- Ammunition/reloads, pickup/drop behavior, sampled hitgroups, richer movement and
  grenade trajectories retain their documented scope/capability limits. Do not present
  unsupported metrics as measured or call project rating a professional rating.
- Career/tournament/map-familiarity effects remain neutral where the roadmap assigns
  them to later work. Manager/tournament/database blocks K+ are outside this checklist.

Any claim of *literal* completion that includes an excluded capability first needs its
scope reconciled with the authoritative roadmap. Do not turn a deferral into a success.

## Next work

Gate 1 (map review and freeze) is closed. Continue with gate 2 (tactical library),
then resolve evidence/measurement prerequisites, run gates 3–5 and perform gate 6.

Selection-change verification only: `:batch:compileTestJava`,
`:viewer:compileTestJava`, `:batch:javadoc` and `:batch:jar` passed. The active
configuration's seven file references and packaged resource names were checked.
No active-map loader, connectivity, tactics or gameplay checks were run. The earlier
888-test/20-series evidence remains evidence for its recorded diagnostic inputs.
