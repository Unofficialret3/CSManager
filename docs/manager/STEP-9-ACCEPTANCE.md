# Manager Step 9 acceptance — opponent report and board goals (technical evidence)

Status on 2026-10-30: implemented and passing automated checks. Technical evidence only; the new tab was not opened in a real window (no display here). Plan: [Step 9](../superpowers/plans/2026-10-30-manager-step-9-opponent-report-board-goals.md).

## What exists
* `OpponentReportView` — rank, points, tier, caller, the opponent's last five series of the season, head-to-head over all seasons, roster as scouting estimates (intervals narrow with the Step 7/8 scouting). `next(career)` finds the next due opponent.
* `BoardGoalsView` — three goals: finish one rank better than last season (first season: start rank; rank 1: stay first), win at least 40 % of series, end with positive cash and no open debt. Statuses `ON_TRACK / AT_RISK` while running, `MET / FAILED` once the season is finished. **Informational only**: no money, contract or game-over consequence, so the calibrated economy is untouched.
* Inbox lines `OPPONENT` and `BOARD`; tab "Opponent & Board".
* Derived views only: nothing stored, no engine or RNG contact, saves and command journal unchanged.

## Verification
`OpponentAndBoardTest` — no opponent without a club or in a break week; one full season: head-to-head equals the series played between the two, form ≤ 5, five roster rows, final goal statuses; a running season has no final statuses.

## Open
* Team-specific tactic selection needs an engine change (plans are chosen per side, not per team) and the owner's go-ahead; not started.
* Whether board goals should ever have consequences (bonus, sponsor reaction, dismissal) is an owner decision.
