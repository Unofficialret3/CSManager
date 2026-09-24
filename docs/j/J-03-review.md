# J-03 plan and critical review — 2026-09-24

## Before implementation

Implement typed economy/equipment decoding from the accepted rules snapshot, then an
immutable ledger with complete round facts and atomic two-team purchase batches. Keep
these pure domain operations separate from Engine integration: J-04 must make inventory
physical before production rounds buy items. No RNG or combat/AI policy changes here.

Use the existing firearm catalog for prices/sides/categories. Validate all economy and
equipment fields and reject unsupported policy tokens rather than silently ignoring
changed semantics. Other snapshot sections remain for their later typed consumers.

Every ledger line identifies round context, team/player, reason, nominal change,
applied change and resulting balance. Integer arithmetic uses a long intermediate
before clamping. Loss tiers belong to stable teams. An immutable round ledger progresses
BUY -> LIVE -> SETTLED; duplicate purchase/settlement is rejected. Next-round/reset
construction requires a settled predecessor and increasing context, with explicit reset
policy; it preserves history. Branching an immutable value is a new diagnostic branch,
not mutation of the original match; the eventual Engine owner replaces its state once.

Purchases validate against a private draft and return a new value only when the entire
two-team batch succeeds, in team A/B order and authored per-team transaction order.
Weapon gifts identify payer and recipient; personal armor/kits/grenades are self-buy
only (inventory transfer physics is not modeled). No negative balances, cross-team gifts,
wrong-side purchases, free inventory refills or refunds. Reject unsupported items and
redundant kit/armor purchases. Saved enemy-side weapons remain legal possessions.

## Critical review / revisions

- Do not trust an arbitrary list of monetary awards: settlement takes typed deaths,
  objectives, survivors and outcome, and computes rewards itself. Validate exactly one
  death per non-survivor, complete roster partition and objective/outcome consistency.
- Fire can kill after its thrower dies: do not reject a dead killer globally. A firearm
  death names a catalog firearm; fire/environment are explicit kinds, not fake weapons.
- Existing events have no completed-defuse actor event: do not invent attribution by
  selecting a CT. J-04 adapter must obtain the actual defuser or add a typed fact/event.
- Timeout loss exclusion is per surviving T, but loss-index update is once per team.
- Refill/helmet prices depend on prior gear. Draft transactions must read the updated
  draft so successive buys cannot double-grant a slot or overspend the payer.
- Carry must not resurrect dead gear. Settlement records survivors; next-round carry
  accepts only survivor entries, validates that equipment was not added, and discards
  all dead-player gear. Physical depletion is supplied later by J-04.
- An explicit reset must be logged as a balance adjustment, not an extra money award.
  Lifecycle authority decides when halftime/OT applies; this domain layer validates
  sequencing but must not independently create a second score state machine.

Hand-worked tests: pistol-loss progression/win recovery; plant+defuse rewards; cap
clipping and teamkill floor; timeout survivors; duplicates and invalid objective facts;
gifts/side restrictions/carry caps; late invalid purchase rollback; armor upgrade and
refill; death loss and halftime/OT reset; malformed rules, unknown policy and IDs.


## Independent arithmetic examples used in tests

| Scenario | Expected result before any later purchase |
|---|---|
| 800 start; five consecutive losses | 2700, 5100, 8000, 11400, 14800; loss tier caps at four |
| Win after that fifth loss | Tier reduces to three; money caps at 16000 |
| Plant then lose to defuse, all ten survive, 800 start | Planter 3600; other T 3300; defuser 4600; other CT 4300 |
| Unplanted timeout, T player 0 dies, other T survive | Dead T 2700; surviving T 800; CT 4050; T tier advances once |
| 15900 balance, AK kill then elimination win | Kill nominal +300, applied +100; win nominal +3250, applied zero |
| 100 balance, teamkill then posthumous fire kill, timeout loss | Teamkill nominal -300/applied -100, fire +300, loss +1900 => 2200 |
| Full armor then helmet in one batch | 650 + 350 = 1000; second transaction reads updated draft |
| Maximum signed-int plant reward from 800 | Applied +15200, balance 16000; no arithmetic wrap |

Every tested ledger also reconciles each entry's applied delta to the final account
balance from initial zero. These are synthetic domain facts, not measured CS outcomes.

## Implementation boundary and review results

EconomyRules strictly validates every economy/equipment field, catalog reference,
capacity and supported policy token. Snapshot object-key order does not affect its
actual-content hash. Retained lifecycle/veto/rating sections are not yet interpreted.
The firearm catalog remains the sole source of firearm prices and purchase sides.

EconomyLedger is immutable and uses ordered private drafts. It rejects stale contexts,
repeated phase transitions, cross-team purchases, unsupported/personal-item transfers,
wrong-side buys, redundant equipment and insufficient funds before returning a new
state. Later-invalid CT purchases leave earlier-valid T purchases unapplied. Branches
from the same immutable predecessor are independent diagnostics; the future Engine
integration must replace its ledger exactly once, not merge branch results.

Fact validation rejects unknown players, duplicate deaths, missing survivor/death
entries, impossible objective attribution and firearm shots attributed after a prior
death. Fire can remain attributed to a dead thrower. Elimination/all-dead/plant outcome
validation follows the existing RoundState contract, including all-dead ties to CT and
planted rounds ending only by defuse or detonation. This layer adds no combat rules.

No live economy, buy AI, damage formula or inventory consumption has been enabled.
J-04 is responsible for physical equipment and the Engine adapter. Changes in this
slice are restricted to economy domain classes, tests and documentation.

## Validation — 2026-09-24

- `./gradlew :engine:test --tests '*EconomyLedgerTest' :engine:javadoc`: passed,
  16 new domain tests. A test compilation typo was corrected; an initial custom-rule
  reset assertion incorrectly expected 800 from a fixture configured to start at
  16000. Corrected that expectation and added a separate frozen-800 reset test.
- `./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc`: passed.
- 818 Java tests: engine 710, batch 66, viewer 21, tools 21; zero failures/skips.
- Javadocs pass with existing warnings (46 engine, one batch); no new economy warnings.
- `git diff --check`: clean. No RNG, clocks, nondeterministic collection iteration or
  module dependencies added. No UI or Python behavior changed in this slice.
- Logs: `/tmp/csmanager-j03-focused.log`, `/tmp/csmanager-j03-validation.log`.

J-03 domain work is complete; production economy remains gated on J-04 inventory and
Engine ownership integration. No calibration or balance promotion is claimed here.

Correction before J-04: active rules are now `simulator-mr12-v2.json`, with the
verified $600 planted-and-defused team bonus. v1 retains the superseded $800 choice
for explicit historical content identity. The worked plant/defuse example above and
its test now use v2. Source: Valve's May 23, 2024 release notes, linked in the rules README.
