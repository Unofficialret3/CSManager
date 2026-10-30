# Manager Step 9 — opponent report and board goals

**Goal:** give the human club two decision aids that need no engine change: a report on the next opponent and season goals set by the board.

**Why not the tactics screen first:** the engine selects tactic plans per *side* (T/CT), not per team, so a team-specific plan pool needs an engine and replay-input change. That needs the owner's explicit go-ahead (CLAUDE.md, roadmap 5) and stays open.

**Architecture:** both are derived views over `CareerState` — nothing is stored, nothing reaches the engine or the RNG, saves and the command journal are unchanged.

## Task 1 — `OpponentReportView`
`OpponentReportView.of(career, club, opponent)`: rank, points, tier, last five series of the opponent (this season, with scores), head-to-head over the current season and the archive, roster rows (name, age, skill interval from `PlayerEstimate.of(player, scoutedMargin)`), caller name. `OpponentReportView.next(career)` resolves the human club's next due opponent. Tests: head-to-head counts, last-five order, scouted margin narrows the intervals, no opponent ⇒ empty.

## Task 2 — `BoardGoalsView`
Three goals derived from the state: (1) **Rank** — finish at or above last season's final position, one better when below rank 1 (season 1 uses the start ranking); (2) **Wins** — win at least 40 % of the club's series; (3) **Solvency** — end the season with positive cash and no open debt. Each shows target, current value and status `MET / ON_TRACK / AT_RISK / FAILED` (final at `SEASON_FINISHED`). Informational: no money or game-over consequence (the calibrated economy stays unchanged). Tests: statuses over a scripted state, season-1 vs later-season targets, no club ⇒ unavailable.

## Task 3 — controller, panes, inbox
`ManagerController.opponentReport()`, `.boardGoals()`; `OpponentPane`, `BoardPane` tabs; the inbox gains an `OPPONENT` line and `BOARD` lines for goals at risk/failed.

## Task 4 — docs, full suite, merge
Acceptance file, DECISIONS, docs/README, roadmap status; full suite; merge with the stash procedure.
