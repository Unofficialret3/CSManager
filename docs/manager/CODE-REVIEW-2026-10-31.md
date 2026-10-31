# Code review of the manager layer — 2026-10-31

Four read-only reviewers covered (1) season/tournament/career core, (2) money, transfers, scouting and views, (3) persistence and codecs, (4) the JavaFX UI. Every finding below was read in the code; the fixes listed under "Fixed" each have a test or a real-window check. Improvements and behaviour changes are **not** applied until the owner approves them (list at the end).

## Fixed (bugs, no behaviour the owner has to decide)
* **New-career dialog started the default club instead of the picked one** — selection is kept across the seed reload; the startup check now picks rank 4 and asserts it comes back.
* **`Ui.euros` read `6.5` as 65 €** — strict German format (`6.500,00`, `6500`, `0,75`); ambiguous input is refused with a clear message; weeks parsed strictly (`UiParsingTest`).
* **Training draft lost** on every refresh or rejected save — the controls are rebuilt only when week, freeze, orders or roster changed; German `0,5` accepted.
* **Navigation during a background simulation** read half-updated state — navigation is locked while it runs; the background thread is a daemon; closing the main window closes the match window; an old match pane is halted before its window closes.
* **One failing page broke all following pages** — each page refresh is isolated and reported in the footer.
* **Decline loan** (ends the career) now asks for confirmation.
* Coach selection reset on refresh, offer selection lost after "Player agrees", stale lineup draft after a roster change (could crash a table cell), `Menlo` font (macOS only), outdated button labels, `lookup` replaced by a field.
* **`ParallelSeries` queued the series it was waiting on again and never removed it** — after about 32 such leaks all prefetching silently stopped; fixed with a "taken" set (`waitingForASlowSeriesNeverLeavesDuplicateEntriesBehind` fails without the fix).
* **A roster hole crashed a parallel run** instead of ending as a collapse — the prefetch skips fixtures that cannot be prepared.
* **Engine abort/guard escaped as `IllegalArgumentException`** while the runner catches only `IllegalStateException` — now `IllegalStateException`, as documented.
* **WINS board bonus could be earned with zero wins** (1–4 series played) — at season end the goal needs a real 40 % share.
* **Scouting re-order in the same week was free** (id counter looked for the wrong prefix).
* **Database opened before `busy_timeout` was set**; the verifier now reports an unreadable table as a finding instead of throwing.

## Checked and left alone
Determinism (no HashMap/wall-clock/shared RNG in decision code), idempotence of bonus and HQ payments, save/restore of the HQ bonus, calendar arithmetic, Swiss/prize tables, parallel snapshot decode, SQL injection, resource handling.

## Owner decisions on the open points (2026-10-31) and what was done
1. **Scouting noise — done.** Intervals shown to the human club are off-centre by a seeded shift of at most 60 % of the margin (`PlayerEstimate.noisy`), the true value stays inside, the shift shrinks with scouting and is zero when fully scouted. The AI still uses exact-centred estimates (calibration unchanged). Asking wages also depend on the hidden ambition value, so they cannot be inverted exactly.
2. **AI remedy wage — done, with the real root cause found.** `AiRosterPlanner.holes()` measured contract eligibility for the current week while a replacement signed in a break week only starts next week, so every filled hole still counted as a hole and the settle loop kept selling players and finally rebooted the club. One purchase from an AI club caused about 40 remedy sales and several reboots in week 1; the counter now uses the week the lineup is judged for. The remedy offer uses the club-aware minimum wage, and AI clubs refuse a sale they could not replace (`canAffordReplacement`). Regression test `AiSaleRepairTest`. **Economy calibration re-run: 16 seeds x 6 seasons, 16/16 played to the end, 0 AI reboots (the earlier card had 1).**
3. **Management card frozen — done.** `ManagementState.frozen`; the card is fixed at the first scouting or headquarters decision and saved as an optional `rules` key (older saves load unchanged).
4. **Domain checks — done where reachable.** In the large world an AI seller's consent is valid only if the club would answer itself (`refusalReason`), so a command stream cannot force a sale below the asking fee. (Legacy 8-team fixtures keep their old behaviour.)
5. **Wage rounding — done.** The club-rank factor is kept exact and only the final wage is rounded half up (before: integer division truncated -92.857 to -92 permille). Effect on any wage at most about 1 permille.
6. **Severance — done.** Releasing a player of the human club in the large world costs the weekly wage times min(4, weeks left); refused if cash cannot pay it; AI releases (only in distress) stay free. Club page: "Release player…" with a confirmation that names the amount.

## Improvements applied
* Controller views are computed once per career state (memo), the redundant second refresh after every action is gone, the "Will sell?" column is computed once per club selection, the management rule card is read once, `answerTransfers` wrapper and unused UI helpers removed, only the three newest season-end snapshots are kept.
* **Not applied (measured first):** incremental save and per-table digests — a save takes 20-85 ms in the test careers (0.7 s load for 750 k characters), so the quadratic growth is not yet a problem and the format risk is not justified; state-construction validation — the real engine costs over a second per series against about 12 ms of state overhead. Both stay on the list if a long career ever gets slow.

## Remaining proposals
* **Saves are O(n²) over a career** (every save re-encodes and re-binds the whole history; WINDOW snapshots never pruned; history tables have no digest) — incremental save, per-table digests, pruning.
* **State construction and journal copying are quadratic per season** (`SeasonState` constructor validation, `commands` duplicate scans) — id sets, validate only where an invariant can break.
* **AI candidate search recomputes the reserve per free agent**; rule cards (`ManagementRules`, default transfer rules) are re-parsed from JSON on every call (hundreds per view).
* **UI**: refresh only the visible page, drop the double refresh (`host.changed()` inside `host.run`), cheap search, cache the "Will sell?" column.
* **Clutter**: unused `Ui.num`/`Ui.page`/`Shell.selected`, `CareerState.withSeasonInPlace` duplicate, unused parameters, duplicated engine loop in `SeasonRunner`/`CareerRunner`, `answerTransfers` wrapper, duplicated `plain()` and offer-preview code in pages, dead schema (`season_archive`, `rules_hash`).
