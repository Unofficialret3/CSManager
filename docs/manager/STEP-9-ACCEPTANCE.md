# Manager Step 9 acceptance — opponent report and board goals (technical evidence)

Status on 2026-10-30: implemented and passing automated checks. Technical evidence only; the new tab was not opened in a real window (no display here). Plan: [Step 9](../superpowers/plans/2026-10-30-manager-step-9-opponent-report-board-goals.md).

## What exists
* `OpponentReportView` — rank, points, tier, caller, the opponent's last five series of the season, head-to-head over all seasons, roster as scouting estimates (intervals narrow with the Step 7/8 scouting). `next(career)` finds the next due opponent.
* `BoardGoalsView` — three goals: finish one rank better than last season (first season: start rank; rank 1: stay first), win at least 40 % of series, end with positive cash and no open debt. Statuses `ON_TRACK / AT_RISK` while running, `MET / FAILED` once the season is finished. **Owner decision (2026-10-30): cash bonuses.** Each goal met when the season ends pays the board's bonus — rank 150,000 €, wins 100,000 €, solvency 50,000 € (`boardBonusCents` in `management-v1.json`) — booked once as ledger kind `BOARD_BONUS` (`board-s<season>-<KEY>`) in the same revision in which the season becomes finished. No contract or game-over consequence. The bonus is not part of the 16×6 economy calibration, which covers AI clubs only; at about 300 k € per season at most it is small against the human club's pools.
* Inbox lines `OPPONENT` and `BOARD`; tab "Opponent & Board".
* Derived views only: nothing stored, no engine or RNG contact, saves and command journal unchanged.

## Verification
`OpponentAndBoardTest` — bonus payment (cash grows by exactly the met goals' bonuses, once, nothing before the season ends or without a club); no opponent without a club or in a break week; one full season: head-to-head equals the series played between the two, form ≤ 5, five roster rows, final goal statuses; a running season has no final statuses.

## Open
* **Owner decision (2026-10-30): everyone uses the same tactics for now.** No tactic selection screen and no engine change; per-team plan pools stay a later option.
* Bonuses are paid by `ManagementService.awardBoardBonuses` from the coordinator's season-end hook; the payment rule is tested on a finished season, the hook itself could not be driven by a human club in the automated runner (a human roster must be valid every week).
* The Solvency status shown after the season includes the bonus cash itself, so it can read MET even if the pre-bonus cash was not positive.

`./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` on 2026-10-30: **BUILD SUCCESSFUL**, 0 failures.
