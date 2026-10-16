# Manager Step 4 — what is still open (as of 2026-10-16)

Step 4 is merged into `main` (fast-forward to `221f977`). Evidence is in
[STEP-4-ACCEPTANCE](STEP-4-ACCEPTANCE.md). This list is what that evidence does **not** settle.

## Needs an owner decision
1. **AI selling price.** AI clubs sell if fee ≥ 4 weekly wages and a covered lineup exists
   (`AiRosterPlanner.ASKING_WEEKS`). The spec has no selling rule; this is a placeholder.
   AI clubs never buy from other clubs; the human seller side therefore never receives bids.
2. **Wage economy.** The minimum-wage formula (≈1,350–1,550 €/week) exceeds the legacy
   1,000 €/week, so the normal money card collapses in season 1, week 4. Needs prize/
   sponsor income (Step 5), a different wage formula or a different start card.
3. **Generated population.** Free agents (12, ages 20–32, skills 45–75), prospects (4/window, ages
   16–20, skills 35–65), personality 30–70, retirement at 40, market exit after 52 free weeks,
   coach catalog and offer rules are all review proposals (`data/manager/transfers-v1.json`).
4. **Coach balance.** AI clubs hire no coaches; no severance; quality values hidden in the UI.

## Not verified
- Human behavior/feel acceptance, Gate 6, cross-OS equivalence.
- The Contracts/Transfers screens were driven only by controller tests and an automated
  desktop smoke check; offer ids are typed by hand.
- Implicit offer resolution inside `NextWeek` (start next week) and mid-season expiry of AI
  contracts have no dedicated test; the 3-season runs only exercise window renewals.
- No independent fresh-context code review of the Step 4 branch (self-review only).

## Known limitations / debt
- `RosterService.release` and contract buy-outs have no command or UI (releasing a bench
  player is not possible); a free agent can only leave via expiry, retirement or transfer.
- `StartNextSeason` is allowed with unfinished renewals; expired starters then cause
  `ROSTER_DECISION` (human) or a reported collapse (AI), not a blocked start.
- Immediate current-week wages reuse the regular ledger id (`wage-w<week>-<payee>`), the plan
  asked for the contract id; an already-paid week is never rebooked.
- `SeasonState` has 24 components plus compatibility constructors; `CareerState` is not
  serializable. There is no savegame: the career lives in memory and only canonical exports
  are written.
- Reserve counts committed wages and loans only; future income never counts.
- Scout, analyst, HQ, sponsors, tier invitations, 50-team world, 6-month calendar: Step 5+.
