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
