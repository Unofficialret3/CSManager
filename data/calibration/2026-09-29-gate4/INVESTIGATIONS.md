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

Do not change `engine/combat`, `engine/perception` or `engine/ai` from these
observations alone. The repository requires explicit go-ahead for those
production folders; a root-caused, reviewable candidate must be prepared first.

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
