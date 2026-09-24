# J-05 implementation review — 2026-09-24

## Plan before implementation

Add a deterministic, explainable buy planner (roadmap J2, J-prework &#167;7) on top of
J-03/J-04's economy: `BuyPlanner.plan(...)` reads one team's own accounts, carry, side,
loss state, role assignments and IGL profile from the existing `EconomyLedger` and
`EconomyRules`/`WeaponCatalog` — never the opponent's hidden loadout — and returns an
ordered, ledger-legal purchase list plus readable reason codes. It does not mutate the
ledger or consume RNG; the engine commits the result through the existing
`EconomyLedger#buy` barrier exactly like a hand-authored batch.

Mode thresholds and package priorities (full-buy/force fractions, eco budget/reserve,
weapon-tier order, utility targets, kit policy, sniper-gift toggle) live in a new
versioned `data/match-rules/buy-policy-v1.json`, loaded by a strict `BuyPolicy` loader
mirroring `EconomyRules`'s own field-validation and content-hash pattern, so thresholds
can be retuned without touching planner code and are fingerprint-ready for J-08's future
replay content hash. Every value is an explicit simulator design choice, not a fitted
or verified professional buy policy.

`BuyStart` gains its own typed decision protocol mirroring `Acknowledge`/`GameplanChoice`
for `RoundStart`: `AcceptBuyRecommendation` accepts the engine's cached recommendation,
`ExplicitPurchases` names a team's own validated allocation. `Engine.buyRecommendations`
computes and caches both teams' recommendations at most once per buy barrier — no RNG,
no recursive buy&#8596;tactic loop, identical for every caller. `Engine.submitBuyDecisions`
resolves each team's `BuyDecision` to its concrete purchase list before committing, and
`AcceptedPurchases` now also records an `Origin` (`RECOMMENDED`/`OVERRIDE`) for reporting
— but replay always reexecutes the resolved purchase list itself, never by recomputing
a recommendation from a later planner implementation. The existing `submitPurchases`
entry point is unchanged in behavior (always `OVERRIDE`), so no prior test needed to
change.

## Critical review (think/critique loop before implementation)

**Enumerate packages or construct one per mode?** J-prework &#167;7 warns against searching
all combinations. `BuyPlanner` performs one deterministic greedy construction per
computed mode (weapon tier, then armor, then kit, then utility, per player in a fixed
processing order) rather than scoring several candidate packages. This is bounded and
explainable but does not explore alternative allocations — e.g. it cannot decide "skip
my own armor to fund a teammate's rifle" outside the one AWPer-gift special case. Recorded
here rather than silently presented as package-search.

**Could self-sufficiency math overflow into a false affordability?** An early draft
summed a per-side "cheapest weapon price" sentinel (`Integer.MAX_VALUE` when a category
has no side-legal weapon) directly with an armor cost before checking it was actually
available, which overflows to a negative number and would make an unaffordable player
look self-sufficient. Fixed with an `UNAVAILABLE` sentinel well below
`Integer.MAX_VALUE`, checked *before* any addition, in both the FULL and FORCE
self-sufficiency sums — a concrete case where the guard needed to be tested, not implied
by "we use MAX_VALUE as infinity" reasoning alone (see `BuyPlannerTest`'s ledger-legal
assertions, which would have caught a resulting illegal batch).

**Does "AWPer" name-matching violate `Role`'s own "never pattern-matched by the engine"
javadoc?** That warning targets the behavioral `RoleRule` scoring engine (`ai`/combat
loop) staying generic. `BuyPlanner` is a different, buy-only layer matching
`data/roles.json`'s own metadata for the `AWPer` role ("purchase priority ... needs
Block J's economy, which doesn't exist yet") — exactly the hook that entry anticipated.
Matching on `role().name().equals("AWPer")` here is a deliberate, scoped exception, not
an oversight; flagged explicitly rather than left implicit.

**Could sniper-gift funding starve or double-spend a teammate?** A single `Purchase` has
exactly one payer, so gifting cannot pool multiple players' money for one item — the
richest single teammate (stable tie-break: highest money, then lowest `PlayerId`) funds
it outright or the gift does not happen. The designated sniper is moved to the front of
the per-team processing order specifically so gift eligibility is checked against
pre-spend team money, not whatever a fixed roster order happens to leave over by the
time their own turn arrives — without this, a rich donor appearing before the sniper in
roster order could already have spent their surplus on their own rifle by the time the
gift is considered. This is still a greedy-order simplification, not a global optimizer:
a team that could only afford the gift by having a *specific* teammate buy a cheaper
weapon instead may still fail to fund it. Documented as a retained limit below.

**Could a legal-looking recommendation still be ledger-illegal?** Armor/helmet costing
is duplicated conceptually between `EconomyLedger.purchase` and `BuyPlanner`'s
`plannedArmorCost`; a drift between the two would silently produce over-budget or
wrong-kind purchases that only fail once submitted. `plannedArmorCost` is written to
mirror the ledger's exact HELMET/KEVLAR branch and price selection, and every acceptance
fixture in `BuyPlannerTest` closes the loop by actually committing the recommendation
through a real `EconomyLedger.buy` call, not just asserting planner-internal state.

**Is SAVE too aggressive at "zero purchases"?** J-prework describes SAVE as "spend
minimally," which could include a cheap armor top-up. Zero purchases is the simplest,
most testable interpretation and matches real "full save" rounds; a future policy field
could relax this without changing `BuyPlanner`'s structure. Recorded as a chosen
interpretation, not an oversight.

## Failure cases and checks

- A team with no legal RIFLE for its side (custom catalog) cannot spuriously read as
  self-sufficient/force-capable (`UNAVAILABLE` sentinel, checked pre-addition).
- Grenade purchases never exceed `smokeLimit`/`flashLimit`/`grenadeTotalLimit`, verified
  by carrying a player already at both limits into a FULL-mode recommendation.
- Armor purchases never recheck a stale "no helmet" branch after `HELMET` already grants
  full armor; KEVLAR/HELMET selection and price exactly mirror the ledger's own branches.
- The designated sniper only receives a team gift when they cannot self-fund any sniper;
  self-funding always wins over gifting away a teammate's money.
- Every `BuyPlanner.Recommendation` produced across all `BuyPlannerTest` fixtures commits
  through a real, unmodified `EconomyLedger.buy` call without throwing.
- `AcceptBuyRecommendation` for a team absent from the cached recommendation map, or a
  stale/duplicate buy submission, behaves exactly as `submitPurchases` already did
  (`IllegalStateException`/`IllegalArgumentException`), since both funnel through the
  same `commitPurchases` core — no new failure mode was introduced on that path.

## Implemented behavior

`BuyPlanner.plan` classifies one team's mode from real ledger state: FULL when enough
players are individually self-sufficient for a rifle-tier-plus-armor package (rifle
price and armor cost computed from the actual catalog/rules, not hardcoded IDs); SAVE
when most players already carry a rifle-tier weapon and FULL isn't reached; FORCE when
enough players can afford at least a cheap weapon (SMG/pistol) plus armor, with the
threshold nudged by the designated IGL's `riskTolerance`; ECO otherwise, bounded by a
per-player budget cap. FULL/FORCE buy weapon tier, then armor/helmet, then CT kits, then
smoke/flash up to policy targets, all in one deterministic per-player pass; ECO buys
only armor and/or a pistol upgrade within its cap; SAVE buys nothing.

The designated sniper (role name `AWPer`) is offered the best sniper their own money
affords; only if they can't afford any sniper does the planner look for a single richest
teammate who can fund one outright, recorded as an explicit gift purchase with that
payer. `Engine.buyRecommendations` computes both teams' recommendations once per buy
barrier and caches them; `Engine.submitBuyDecisions` accepts a mix of
`AcceptBuyRecommendation`/`ExplicitPurchases` per team, resolves each to a concrete
purchase list, and journals it with its origin — replay reexecutes the resolved
purchases directly, independent of the planner. `Engine.submitPurchases` is unchanged.

## Controlled examples and findings

- A fresh $800 pistol-round ledger plans ECO, spending at most the $700 per-player cap
  (e.g. an unowned pistol upgrade within budget) and commits legally.
- A $9000-per-player ledger plans FULL for both sides: a side-legal rifle, full
  armor/helmet, and both smoke and flash, never a T-only weapon on the CT side or vice
  versa.
- A team that survived a timed-out round with rifles already in hand (via the real
  `timeoutSurvivingT: NO_LOSS_AWARD` rule, not a shortcut) and low money plans SAVE with
  zero purchases.
- A player carried into the next round with partial armor and grenades already at their
  carry limits gets exactly an armor refill (`KEVLAR`, not a repurchased `HELMET`) and no
  smoke/flash purchase.
- A designated sniper with $9000 self-funds the best affordable sniper (reason:
  "self-funded"). A designated sniper carried at $1600 (below even the cheapest sniper)
  with one teammate carried at exactly $4750 receives an AWP funded entirely by that
  teammate (reason: "team gift from &lt;id&gt;"), while the other, poorer teammates are
  correctly passed over as donors.
- Through the real `Engine`: `buyRecommendations` returns the same cached instance on a
  second call within one barrier; accepting it actually equips `RoundState` players with
  the recommended primary weapon and exactly the recommended smoke count (no invented
  utility); an explicit override for one team and an accepted recommendation for the
  other are journaled with `OVERRIDE`/`RECOMMENDED` respectively.

## Retained limits

Mode selection and per-player packages are one deterministic greedy construction, not a
scored search over enumerated team packages — a documented simplification, not a claim
of optimal allocation. Sniper-gift funding only draws from the single richest teammate's
pre-spend money in a fixed processing order; it cannot ask a *specific* teammate to buy
cheaper so another can afford a sniper. Sniper gifting and kit purchases are FULL-mode
(and FORCE-mode, for kits) only, never ECO/SAVE — real teams occasionally force-buy an
AWP, which this planner never attempts. All CT players who can afford a kit buy one in
FULL/FORCE; the planner does not implement a "buy fewer kits to save money" policy.
Force-capability and self-sufficiency thresholds ignore per-player already-owned-pistol
exclusion when estimating the cheapest weapon price (a catalog-wide minimum is used for
the threshold only; actual purchases still respect ownership). Real score/matchpoint
context is not an input, since regulation/score (J-06) is not implemented yet; only loss
state and money are available today. Viewer/batch UI wiring for buy decisions remains
J-10, matching J-01 through J-04's own scope boundary.

## Validation

`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist`
passed on 2026-09-24: **837 tests**, zero failures, errors or skips (engine 729, batch
66, viewer 21, tools 21). Javadoc warning counts are unchanged from J-04 (engine 46,
batch 1) — no new warnings introduced. Focused tests: `BuyPlannerTest` (mode selection
for pistol/full/save/depleted-armor fixtures, AWPer self-fund and team gift, side
legality, carry-limit respect, real ledger-legal commits) and `BuyPlannerEngineTest`
(recommendation caching, real player equipping with no invented utility, explicit-vs-
recommended journal origin) through the production `Engine`.
