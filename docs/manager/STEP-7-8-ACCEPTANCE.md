# Manager Step 7/8 acceptance — scouting department, scouting orders, inbox (technical evidence)

Status on 2026-10-30: the scouting department, paid scouting orders and a derived weekly inbox are
implemented for the large world and pass their automated checks. **Technical evidence only:** no human
acceptance, and the real-window checks need a desktop session that was not available here.

## What exists

* **Rules** — `data/manager/management-v1.json` (`ManagementRules.bundled()`): levels 0–3 (upgrade prices 200 k / 500 k / 1 M €),
  1 / 2 / 3 / 5 parallel orders, an order costs 50 k €, estimates start at ±10 and narrow by 2 / 3 / 4 / 5 per week down to a
  floor of ±4 / ±3 / ±2 / ±1 for the level.
* **State** — `ManagementState` (level, running orders, reports) is part of `CareerState` (6th component), saved in the hot snapshot
  (optional key `management`, so earlier saves load unchanged) and updated by the weekly hook after `NextWeek`.
* **Commands** — `UpgradeScouting`, `OrderScouting(player)`, `CancelScouting(player)`: revisioned, idempotent by id, journaled
  (`CareerCommandCodec`). Payments are booked as an Operations outflow (`LedgerEntry.Kind.OPERATIONS`, drains the Operations pot
  first) and must leave the club's liquidity reserve intact.
* **Rules of use** — large world and a managed club only; own players are exact; no second order for one player; no order when the
  floor is reached; orders for players who retire or join the human club are dropped; cancelling refunds nothing but keeps what was learned.
* **Estimates** — `PlayerEstimate.of(player, margin)`; the Transfers view shows each other player with the scouted margin.
* **Views / UI** — `ScoutingView`, `InboxView` (results of this and last week, invitations, contract and money warnings, open offers,
  fresh scouting reports, rank line — all derived, nothing stored); `ScoutingPane` and `InboxPane` tabs in the manager window.

## Verification

* `ManagementServiceTest` — no scouting without a club, order cost and narrowing to the floor, slot limit, own players, cancel,
  state codec round trip, views, coordinator idempotence / stale revision / weekly hook.
* `StateCodecsTest` — every journaled command (now including the three scouting commands) round trips.
* `ManagementSaveTest` (persistence) — level, orders and reports survive a save and load.
* Legacy 8-team month and earlier saves are untouched (management is absent ⇒ initial state).

## Not done / open

* Real-window check of the two new tabs; the order field takes a player id typed in (no row action in the Transfers table yet).
* HQ / equipment match bonuses stay an open owner question; club profile / goals and tactic-selection screens are not started.
* Human acceptance of the scouting prices and speeds (all in `management-v1.json`).

## Result of the full run



`./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` on 2026-10-30: **BUILD SUCCESSFUL**, 0 failures.
