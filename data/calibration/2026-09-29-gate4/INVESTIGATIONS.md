# Gate 4 investigations queued before control outcomes

These are questions, not proposed weight changes. Preserve the untreated
control and use separate training, validation and confirmation seeds before
promoting any candidate. The Gate 4 [design](../../../docs/superpowers/specs/2026-09-29-gate4-behavioral-acceptance-design.md)
sets the primary spatial outcomes and nonregression margins.

| Question | Existing adverse evidence | Required discrimination on current active pool |
| --- | --- | --- |
| Sparse defuses | J-11 diagnostic pool: 2 defuses / 467 plants; Gate 4 pilot active pool: 43 / 112. | Compare planted-round denominators by map, gear, CT survival at plant, distance to bomb, route/action after plant and fuse outcome. Repeated diagnostic geometry is a distinct cohort, not the active-pool control. |
| CT retake non-approach | Prior seven BO1 probe: 11 explosions with at least two CTs alive at plant and none within six cells. | Join independently verified explosion outcomes to the versioned spatial sidecar; separate no displacement, death in transit, short observation, already-near-bomb and retained wrong-site action. Do not infer call quality from distance alone. |
| Trace-2 survival | Route-preview intent shifted the >135° back-turn bucket without a resolved increase in all outside-cone killings. | Reproduce on matched active maps; pair turn-time and round survival/win outcomes. A direction-bin shift alone is not a survival loss. |
| Economy and buys | The pilot had 2 / 150 all-ten armored rifle/sniper rounds. | Report exact post-buy gear strata, spend, survivor carry, loss recovery and aborts. Do not compare all rounds with the Mirage full-buy reference. |
| Utility effectiveness | Raw throws do not establish useful effect; event blinds can overlap and smoke LOS is unavailable. | Preserve throw and enemy-blind exposure counts separately. A causal flash-throw or effective-smoke metric needs a new verified attribution/visibility observer; report `N/A` until then. |
| Attribute and pressure effects | Historical Consistency, Communication and Discipline sweeps include adverse role/map contexts; J-09 Composure was only a bounded mechanism pilot. | Repeat paired sweeps in J equipment/economy/lifecycle, with actual assignments and pressure context. Keep neutral-pressure Composure and Consistency independent. Adherence is not a universal win bonus. |

The retained J-11 `rounds.csv` files put the two diagnostic defuses in pool
slot 0 (2/188 planted endings); slot 1 had 0/166 and slot 2 had 0/113.
Those slots reuse control/Map1 geometry and explicit phase plans. This
locates the sparse cases but does not distinguish geometry, plan, buys or
retake behavior. The active pool's templated tactics make a direct rate
comparison confounded even on Map1 geometry.

The separate, fully event-verified C1 **untreated training baseline** gives a
population-scale check of the Map5 pre-plant attrition lead. The [analysis
source](map5-attrition-analysis.py) reads all 500 complete BO1s for each of
Map3 and Map5 and retains the [counts and whole-match intervals](MAP5-ATTRITION.json.txt).
The `.json.txt` suffix keeps this post-freeze analysis output outside the
runner's `data/**/*.json` match-input fingerprint; the file still contains
ordinary JSON and is not loaded by the simulator.
At plant, four or five CTs remain in **6,957/9,223 (75.43%, 95% bootstrap
74.57–76.23%)** Map3 plants, versus **3,675/10,253 (35.84%, 34.91–36.75%)**
Map5 plants. Even within that surviving-count stratum, defuses are
**5,532/6,957 (79.52%)** on Map3 and **915/3,675 (24.90%)** on Map5. Thus
earlier CT deaths are a substantial population difference, but they do not
by themselves explain Map5's low defuse rate. The same analysis includes
every survivor-count cell, including zero occurrences of a plant with no CT
alive in these exports. This is an observational cross-map comparison with
different geometry and tactics, not a controlled map or combat effect.

Do not change `engine/combat`, `engine/perception` or `engine/ai` from these
observations alone. The repository requires explicit go-ahead for those
production folders; a root-caused, reviewable candidate must be prepared first.

## Map5 sparse-defuse discrimination on the complete control

The separate [post-loss buy-state analysis](POST-LOSS-REPORT.md) rechecks
all 3,700 complete control series and conditions immediate recovery on
the previous loser's next-round side and post-buy gear. Map5 CT recovery
is 1,843/7,621 (24.18%) with 0–1 armored-rifle players and 110/353
(31.16%) with 2–5. The higher-gear cell is sparse and observational;
the adverse result remains, and a causal buy-policy intervention still
needs to distinguish money, carry, pressure, map and plan effects.

The verified [3,700-unit control report](CONTROL-REPORT.md) shows that the
active Map5 cohort is a different failure mode from the Map4/Map6 no-six-cell
retakes. Map5 has 1,703 defuses in 10,123 planted rounds (16.82%), but only
648 of 8,220 eligible explosions (7.88%) have no CT observed within six bomb
cells. Its CT win rate is 2,903/11,380 (25.51%). Thus a missing bombward
approach cannot by itself account for most Map5 losses. This is a descriptive
constraint on candidate selection, not proof that CTs entered safely or had a
feasible defuse.

The adverse result persists across the exact **post-buy** armored rifle/sniper
strata in the same machine report. Map5 CT win / defuse-given-plant rates are
27.18% / 19.06% in 0–1 gear (2,487 rounds), 24.45% / 15.72% in 2–5 gear
(8,181), 25.00% / 15.38% in 6–9 gear (148), and 33.69% / 23.51% in all-ten
gear (564). The 6–9 cell is sparse; these are observational strata, not a
controlled buy-policy contrast. Even the all-ten cell remains adverse. The
next Map5 trace study must distinguish CT deaths during entry, lost site
fights, fuse timing and map/plan effects before a buy or retake parameter is
promoted.

The separate [physical survivor-equipment replay](EQUIPMENT-REPORT.md)
confirms the end-round imbalance in all 500 Map5 BO1s: CTs survive
7,537/56,900 player-rounds (13.25%) versus T 30,347/56,900 (53.33%).
Only 787/7,537 surviving CTs retain armor (10.44%), although 6,577/7,537
retain a rifle/sniper-category primary (87.26%). This is a survivor
inventory observation, not armor at impact or evidence that one equipment
choice caused the sparse defuses.

An exploratory exact-join of the **first 20 Map5 control matches** (423
planted rounds) finds 315 bomb explosions after at least one CT was observed
within six cells post-plant, versus 34 explosions classified as early
`approached` without ever reaching six cells. Another 66 explosions were
`no_approach` in the first ten seconds but later reached six cells. These
outcome-selected categories reinforce the need to inspect the entry/fight/
defuse sequence, not just route proximity. The 20 matches were selected by
seed order after seeing the complete control, so this join is a trace probe,
not an independent acceptance estimate.

One concrete entry-fight example is Map5 seed `4204104000`, round 6
(series event hash `31a7b9a1e09bc3baf264fc80752c7cc7ecf213ebfa0ee1f998099cb7f69749a5`).
Four CTs are alive at the A plant on tick 3919; at least one reaches within
six cells. CTs kill three Ts after plant, but two surviving Ts kill all four
remaining CTs by tick 4178, and the bomb explodes at tick 4319. The event
schema does not expose defuse-start attempts. This supports a post-plant fight failure in this one
round; it does not identify whether positioning, timing, utility or combat
balance caused the population-level Map5 gap.

A **seed-order trace probe**, using the first 20 frozen BO1 matches
on Map3 and Map5, further separates pre-plant numbers from post-plant
approach. At the first planted tick, Map3 has four or five CTs alive in
310/413 planted rounds, versus 168/423 on Map5. In those same selected
rounds, Map3 defuses 177/186 plants with five CTs alive, whereas Map5
defuses 12/23; with two CTs alive, the counts are 9/17 and 12/132.
This strongly suggests that Map5's very low defuse rate is compounded by
earlier CT attrition and worse fight conditions even after reaching the bomb.
It does not isolate map geometry from plan, buy, target or combat effects;
the 20-match probe is not the population estimate or a parameter verdict.

## First map-specific control trace probes — exploratory, 2026-09-30

The [complete control](CONTROL-REPORT.md) concentrates conditional no-six
explosions on Map4 (1,281/1,874) and Map6 (1,871/2,763). The following are
the first such rounds in seed order in those arms. This selection was made
**after** viewing the control rates and is diagnostic, not an independent
sample or a candidate comparison. Distances are straight-line bomb cells
from the read-only sidecar; the six-cell criterion counts living CT samples.

| Exact series / round | Ordered event and spatial observations | Discrimination still needed |
| --- | --- | --- |
| Map4 seed `4204103001`, round 0; event `fd7cff180498ee78a32c6955c23a5a5932f6a0373ab26acb1cbe4b0adf19a7ae`, sidecar `027523bebb30172c927afc09ed71eb076402f6ab08e8e8a2229a66a0e94ae32f` | A-site plant at tick 217; two CTs alive at plant, 14.2 and 42.1 cells away. Both report `Hold` for most or all of the first 100 post-plant ticks; the nearer CT is 23.1 cells away at +10 s. Both later close to at least 7.2 and 11.4 cells while alive, then die. No CT `CALL_ISSUED`/`CALL_DELIVERED` appears after plant in this round. | Why the near CT initially moves farther away; whether it had a bomb-relevant destination, safe entry route or enemy contact. A missing call event alone does not prove a wrong call. |
| Map6 seed `4204105000`, round 12; event `d512fc38b5ea4010c8e2004b28eb01f7e2017e11b9bc208e8d6c60768d41263e`, sidecar `0bff641efd7dcd855b7f98655cfea21ea1aa0d372220ea6d5927b271404fb1c2` | B-site plant at tick 7806; two CTs alive at plant, each 56.2 cells away. A CT `fallback` call was delivered at tick 7804, before the plant. Both report `Hold` during almost all of the first 100 post-plant ticks and are 62.9 and 56.7 cells away at +10 s. They later close to roughly 24 cells while alive, then die. | Whether delayed bombward movement follows the pre-plant fallback objective, route geometry, threat contact or post-plant action selection. The observed movement does not establish intent. |

These two rounds support a narrower next measurement: for every eligible
plant, join the delivered CT call and post-plant cached destination to the
time of the first sustained bombward movement, then stratify by map, plant
distance and CT survival. A mechanism test should distinguish a defender
holding under a still-valid objective from a defender who has a retake
destination but dies on the route. The existing sidecar does not expose
dynamic visibility or the full decision score, so those require a verified
observer or a bounded source-level audit before any coefficient change.

The additive [action-zone probe](ACTION-ZONE-PROBE.md) replays the first five
no-six explosions on each of Map4 and Map6 with identical event hashes. It
shows non-bomb CT `Hold` zones at plant in those ten selected failures, with
some later switching and bombward movement. This narrows the next population
measurement but is outcome-selected exploratory evidence, not a treatment
result or proof of a universally wrong call.

An exploratory scan of the first **five** no-six explosions in seed order on
each of Map4 and Map6 found `Hold` in most first-10-second CT samples in all
ten rounds. Map4 still has cases with a CT closing 26–31 cells in that same
window; Map6 includes rounds where all surviving defenders initially move
farther from the bomb. `Hold` is an action label, not a proof of zero
movement or a wrong destination. This scan narrows the hypothesis to
post-plant action/destination timing and does not estimate its population
frequency; the full frozen series, including successful retakes, must be
measured before selecting a policy change.

A bounded source audit identifies the decision seam to inspect next:
`TacticalAi.candidatesFor` always offers CT `Hold` at both sites; a delivered
gameplan zone call binds the CT's `Hold` objective through
`applyGameplanZoneCall`; `profileFor` uses the RETAKE spatial profile only
when that action's zone equals the planted site. A bomb-state change forces
an action review, and `applyObjectiveDeadline` can override the scored action
with `Defuse` only when its feasibility/urgency rule fires (or no enemy is
alive). This makes the post-plant selected action **and its zone**, plus the
deadline feasibility trace, the necessary observations for deciding whether
a retained non-bomb Hold is causal. The current sidecar records `Hold` but
not its zone or the decision-score/override trace; the source audit by
itself is not a demonstrated bug or authorization for a policy edit.

## C1 call-transition treatment — rejected 2026-10-01

The [complete paired training decision](C1-TRAINING-DECISION.md) tested the
missing-call hypothesis with only three CT tactic templates changed. It
resolved a Map6 no-six improvement but not Map4, so the candidate was
rolled back. In an exploratory first-20-match Map4 probe, the fraction of
eligible plants with a planted-site `Hold` in ten seconds rose from 56.17%
to 93.42%, yet the full C1 Map4 arm still had 1,217 eligible no-six
explosions, 1,216 with all initially living CTs dead by the last observed
tick. Action-zone selection was changed, but safe arrival and survival were
not demonstrated. This is a diagnostic constraint on the next route/contact
study, not proof that a particular route policy or combat parameter caused
the deaths. The three data files now again match the frozen baseline.

## Rifle/armor package priority — 2026-10-02

The [complete budget diagnostic](BUY-BUDGET-REPORT.md) independently reverified all
3,700 control series against original content and replay hashes. Map5 CT has
31,390/49,137 qualifying first self-paid rifle buys (63.88% [62.88,64.88]): a cheaper
legal rifle plus the full armor package was affordable, the selected rifle consumed
that budget, and post-buy armor was zero. This establishes policy exposure, not a
causal explanation of CT deaths or defuses. C2 reserves affordable armor only for
otherwise unarmored ordinary CT rifle choices; its [card](candidates/2026-10-02-ct-affordable-armor.md)
requires fresh paired survival/defuse gains and all-map nonregression. No C2 outcome
is available.


The [complete impact report](IMPACT-REPORT.md) now retains exact armor-at-impact and firearm opening visibility/support for all 3,700 untouched control series, including separate BO3 map/side cells. Earlier match-only null fields remain historical; this separate verified observer supplies these population measurements. Dynamic useful utility and bomb coverage remain open.


C2 is rejected on the [complete 500-pair Map5 target report](C2-TARGET-REPORT.md): survival −0.6123 pp [−1.2241,+0.0198], defuses/plant +0.2726 pp [−0.6945,+1.2664]. Neither resolves above zero despite much higher CT armor. The accepted policy is unchanged, later stages remain unused, and Gate 4 is open. Exact flash attribution passed excluded control pilots and the complete 3,700-series capture is underway; the full attribute campaign is running at its declared budget.


Gate 4 execution update (2026-10-02): the [dynamic sight pilot](SIGHT-PILOT.md)
reconciles 65 original control rounds and pins the isolated observer that passed
1,193 Java tests. Full smoke-occlusion, exposed JUST_STOPPED/STANDING and physical
bomb/defuser-sight capture is running across all 3,700 controls. The
[additional flash-window pilot](FLASH-INCREMENTAL-PILOT.md) distinguishes ordered
marginal living intervals from repeated positive exposure; population reduction
requires the complete matching primary flash report. The
[across-match sweep pilot](SWEEP-PARALLEL-PILOT.md) verifies exact control signatures;
the full 792-arm/366,300-unit campaign now resumes with four independent owners.
These are measurement/execution results, not completed population acceptance.

The [trace-2 survival plan](../../../docs/superpowers/plans/2026-10-02-gate4-trace2-survival.md)
starts an isolated diagnostic route-preview ablation. Its mechanism fixture fails
on accepted source and passes when only that seam is disabled. Full test inventory
and runtime review precede fresh paired population execution; deliberately removed
route-preview behavior is not a production-compatible policy change. Accepted
engine policy, frozen maps/atlases and exact CS2 evidence remain unchanged.

Trace-2 execution freeze (2026-10-02): the four excluded diagnostic pilots pass
exact serial/parallel/replay and independent verification. The retained
`data/calibration/2026-09-29-gate4/TRACE2-PILOT.md` records the sole runtime class
change and all seven deliberate/trajectory-dependent Java fixture failures
(1,175/1,182 pass); this isolated ablation is not production compatible. The
fresh 2,000-execution survival diagnostic is ready under its fixed comparison
card. No policy promotion, held-out verdict or Gate 4 completion is claimed.

Gate 4 complete measurement update (2026-10-03): full flash, marginal flash and dynamic sight reports now retain all 3,700 original controls, exact replay/statistics/event identity and whole-series uncertainty. See `data/calibration/2026-09-29-gate4/{FLASH,FLASH-INCREMENTAL,SIGHT}-REPORT.md`. Physical effect, smoke geometry, sampled stopping exposure and bomb sight do not themselves establish tactical usefulness.

Trace-2 survival diagnostic is complete (`data/calibration/2026-09-29-gate4/TRACE2-REPORT.md`): 500 paired fresh matches per Map1/Map6, 2,000 zero-abort verified executions. Ablation minus accepted route preview: Map1 CT survival −4.550 pp [−5.325, −3.752], T +2.251 pp [+1.401, +3.132]; Map6 CT +3.783 pp [+3.030, +4.566], T +2.245 pp [+1.475, +3.000]. Map1 CT win rate falls 2.330 pp; Map6 win-rate difference unresolved. Independent review exactly reproduced primary bootstrap intervals. This resolves sensitivity, not universal superiority or policy acceptance. Round duration changes confound interpreting sampled lifetime as reaction/turn behavior. The isolated ablation remains unmerged and production incompatible; seven diagnosed fixture failures are retained. Exact CS2 artifacts, maps/atlases and accepted engine policy remain unchanged. Gate 4 remains open while full curves and remaining behavioral requirements proceed.

Independent Gate 4 follow-ups (2026-10-03): `PRESSURE-PILOT.md` retains fixed public-importance LOW/HIGH mechanism proof, all diagnosed production-incompatible test failures and twelve excluded BO1/BO3 contexts. The six-arm full card is 1,000 same-seed paired matches across seven maps (6,000 executions); numeric deficits remain endogenous. `STYLE-PILOT.md` verifies one-axis disposition/caller and active phase-slot role isolation, plus 22 excluded contexts with 44 duplicate complete live/replay executions. These do not substitute for readable paired traces or complete population uncertainty. `CALIBRATION-PREPARATION.md` connects completed sight/impact/trace-2 evidence to remaining mechanism joins; no constants are tuned. Files live in `data/calibration/2026-09-29-gate4/`. Accepted policy, exact CS2 evidence, maps/atlases and the running full attribute campaign are unchanged; Gate 4 remains open.
