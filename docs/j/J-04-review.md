# J-04 implementation review — 2026-09-24

## Plan before implementation

First activate simulator-mr12-v2 ($600 plant/defuse team bonus), preserving v1 as
historical content and updating tests/provenance. No other economy values change.

Add an explicit economic repeated-round entry point on the existing Engine, retaining
fixed map/sides until J-06. A BuyStart barrier accepts an atomic two-team purchase batch
through the J-03 ledger; RoundStart tactic selection follows. Assemble fresh Players,
attach each ledger Loadout before ticking, settle from actual round facts, then carry
only the actual surviving, depleted inventory into the next buy phase. Journal purchase
requests separately from tactics; no buy AI is implied until J-05.

Player owns one optional physical inventory in the equipped mode. RoundSimulator uses
its actual primary (otherwise secondary) for acquisition, damage, interval and emitted
weapon IDs. AI inventory queries use this same owner. Successful simulator throws
consume once; direct calls cannot bypass inventory. Legacy diagnostic rounds retain
their explicit shared weapon and existing AI grenade counters so old experiments do
not silently become pistol rounds. Equipped mode rejects unsupported Molotov throws.

Defuse duration comes from actual kit ownership. Capture the actual Defusing actor
before terminal transition, since the current Defused record contains no identity.
The economic adapter must use that actor; it cannot guess a CT from roster order.

## Critical review: armor granularity

The existing combat model uses expected head/body damage, not sampled hitgroups. J-04
must not label an averaged quantum as a headshot or add an unreviewed RNG draw. Preserve
the existing unarmored expected damage. Introduce an explicit expected armor-resolution
policy: split expected head/body contribution using the same existing head probability;
body is eligible for armor, head only with helmet. Absorbed health is bounded by available
armor; cost is 0.5 armor units per prevented health, rounded up per expected quantum.

This is a **simulator approximation**, not a verified CS2 depletion algorithm. Existing
weapon penetration values are inherited from the documented catalog. Controlled example
tests establish arithmetic and helmet/depletion behavior, not empirical game equivalence.
The plan's source-backed exact armor gate cannot be claimed complete without controlled
primary evidence; document it as a retained calibration limit. Do not change aim/reaction
curves, firing cadence, RNG consumption, ammunition, movement speed or fire damage.

## Failure cases and checks

- Reject buy before MatchStart, stale/repeated buys and tactic submissions at BuyStart.
- Invalid batches leave engine phase, ledger, journal, events and RNG unchanged.
- No grenades on pistol defaults; smoke/flash buying must change actual feasible actions.
- A physical throw decrements the inventory exactly once; no AI double-decrement.
- Complete-round settlement comes from actual kill/plant/defuse facts, without inventing
  rewards for unexplained deaths. Existing fire reward/export capability gates remain.
- Per-shooter weapon IDs in events must agree with timing/damage used on that hit.
- Armor quantity depletes, helmet affects head contribution, and health damage is capped.
- Kit changes actual defuse completion; cancellation/restart rereads the actual owner.
- A two-round economic run must preserve spent inventory/saved weapons, clear dead gear,
  update money from actual outcome and replay identical accepted purchases/tactics.
- Run focused mechanism/integration tests, full Java suites and Javadocs; keep the
  fixed-loadout mode unchanged. Full regulation, buy policy and series remain later work.

## Implemented behavior

`Engine.economyRounds(fullSetup, mapIndex, count, rules, seed)` now runs dependent
equipped rounds on one fixed map/side assignment. After MatchStart, `BuyStart` requires
an atomic two-team purchase batch; only then does RoundStart select tactics. Failed
buys leave ledger, phase, events, journals and RNG unchanged. AcceptedPurchases records
the exact authored requests in team order; EconomyAdjusted appends committed ledger
entries to the same typed event stream. The old fixed-loadout mode remains separate.

Fresh round players receive the ledger inventory before simulation starts. Primary
weapon wins over secondary; the actual weapon drives acquisition/interval/damage and
Damage/Kill attribution. Physical smoke/flash counts are read by the ordinary AI and
consumed by the simulator once. Empty buys grant no utility. Direct throws cannot
bypass inventory or spend on an invalid target; physical Molotov throws are rejected
while the fire integration gate remains open. Unused grenades, armor and survivor
weapons come from terminal player inventory, not pre-round purchase counts.

The simulator captures the real actor immediately before Defusing becomes Defused.
Economic settlement reads actual current-round kill/plant events, that completed
actor and actual survivors. It does not assign a default CT or invent world deaths
for missing events. Surviving loadouts and settled cash open the next buy phase.
The $600 planted-loss award is exercised through an actual plant/defuse engine round.

## Controlled examples and findings

- Existing expected zero-aim test weapon: 100 body damage, 4x head multiplier,
  5% head expectation, 0.5 penetration, no falloff. Unarmored expected damage 115;
  kevlar-only 67.5 with 24 armor consumed; helmet 57.5 with 29 consumed; one remaining
  armor unit permits only two prevented health damage (113 health damage, one armor).
  These are independent arithmetic examples of the declared simulator policy.
- Two actual simultaneous shooters with 300 versus 600 RPM and harmless bullets emit
  their own weapon IDs and a 2:1 firing interval ratio; armored health damage and armor
  depletion occur in RoundSimulator, not only a standalone formula test.
- Actual legal defuse attempts complete after 50 ticks with a kit and 100 without.
  A first timer fixture left a co-located live attacker shooting the defuser; it was
  corrected to isolate timing after planter death rather than disabling combat rules.
- Ordinary scored AI throws exactly one owned smoke, consumes it once and releases
  the existing effect-readiness phase after bloom. Unbought grenades never appear.
- Two economic rounds settle money, carry the actual spent smoke count and saved pistol,
  and allow a funded rifle purchase in the next round. Reexecuting accepted purchases
  and tactics reproduces the full event stream and remaining RNG state.
- The initial crowded, harmless-combat objective fixture's autonomous AI allowed a bomb
  explosion despite owning kits. This is not evidence that kits improve defuse choices.
  The attribution test now invokes a legal plant and defuse through RoundState while
  the actual simulator owns completion; it validates actor/reward wiring, not autonomous
  objective-policy quality. No scoring weights were tuned to force the desired outcome.

## Retained limits

Armor is expected head/body damage with integer depletion, not sampled hitgroups or
verified CS2 hit/armor rounding. The simulator's 0.5 depletion cost is explicit and
unverified. The plan's primary-evidence armor calibration gate remains open; tests of
our arithmetic must not be described as a fit to actual CS2 damage.

There is no ammo/reload or dynamic active-weapon switching, pickup/drop simulation,
weapon-weight movement speed, armor absorption for fire, buy recommendation AI,
regulation/halftime, full-series UI or self-contained match replay in this slice.
The legacy single-round replay cannot encode this economic mode; the new accepted
input journals plus the explicit frozen setup/rules are an in-memory reexecution
contract until J-08. The current tactic evaluator still scores its existing style/read
inputs, not purchased inventory; inventory-informed selection belongs with J-05's
restricted own-team buy/tactic context. Execution nevertheless enforces owned items.

The economy debug accessor exposes the complete ledger. Future player controllers
must receive an own-team projection; do not use this debug API as a hidden-enemy
purchase oracle. Existing round-only metrics/export reject economy streams instead
of misreporting them as one fixed-loadout round.


## Validation

`./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc :batch:installDist`
passed on 2026-09-24: **828 tests**, zero failures, errors or skips (engine 720,
batch 66, viewer 21, tools 21). Javadocs and the batch distribution built successfully;
existing Javadoc warnings remain (engine 46, batch 1). Log:
`/tmp/csmanager-j04-validation.log`. Focused tests cover mixed physical weapons,
finite armor, kit timing, single-use AI utility, atomic buy rejection, two-round
carry/reexecution, actual defuser attribution, and historical v1 versus corrected v2.
