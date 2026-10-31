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

## Needs the owner's decision
1. **Scouting hides nothing** — estimate intervals are centred on the true value, and the free offer preview reveals the exact minimum wage and asking fee. Make intervals noisy (seeded) and/or hide the thresholds? (changes the scouting design)
2. **AI "sell instead of release" remedy never works in the large world** (its offer ignores the club-aware minimum wage). Fixing it makes AI clubs sell in distress; in a real-window run this produced a dissolved club in week 1, so it needs a re-run of the economy calibration. Not applied.
3. **Management rule card is not frozen in the save** — editing `management-v1.json` changes costs of existing careers and can break a save. Freeze it in the career (format change).
4. **Domain layer does not check who submits an offer or consent** — only the UI does. Only reachable by editing a command journal, but the replay promise suggests moving the check into the coordinator.
5. **Wage factor truncates instead of rounds** (`-92` instead of `-93` permille) — shifts all large-world minimum wages by up to 1 permille.
6. Release-and-resign at the minimum wage has no severance (design question).

## Proposed improvements (nothing applied)
* **Saves are O(n²) over a career** (every save re-encodes and re-binds the whole history; WINDOW snapshots never pruned; history tables have no digest) — incremental save, per-table digests, pruning.
* **State construction and journal copying are quadratic per season** (`SeasonState` constructor validation, `commands` duplicate scans) — id sets, validate only where an invariant can break.
* **AI candidate search recomputes the reserve per free agent**; rule cards (`ManagementRules`, default transfer rules) are re-parsed from JSON on every call (hundreds per view).
* **UI**: refresh only the visible page, drop the double refresh (`host.changed()` inside `host.run`), cheap search, cache the "Will sell?" column.
* **Clutter**: unused `Ui.num`/`Ui.page`/`Shell.selected`, `CareerState.withSeasonInPlace` duplicate, unused parameters, duplicated engine loop in `SeasonRunner`/`CareerRunner`, `answerTransfers` wrapper, duplicated `plain()` and offer-preview code in pages, dead schema (`season_archive`, `rules_hash`).
