# Manager UI overhaul — one playable game shell

**Goal:** replace the prototype tab dump (text areas, raw ids, free-text fields) with a coherent manager UI the owner can actually play and test: navigation, dashboard, tables, dialogs, and the whole career loop from a new game to the next season.

**Spec / inputs:** `roadmap2manager.md` §O ("Kernansichten: Posteingang/Woche, Kader, Training, Kalender/Turniere, Ranking, Office, Transfers, Matchvorbereitung"; three match modes), the existing controller API (`ManagerController`, unchanged rules and state), and the screenshots of the current UI (tool below).

**Rules of the job**
* **View layer only.** No change to rules, state, engine, saves or the command journal. Everything goes through `ManagerController`; new read-only projections may be added to the manager module only if a screen cannot be built from existing views.
* **Real screenshots, not guesses.** `./gradlew :viewer:uiShots -PuiShotsDir=<dir> [-PuiShotsWeeks=n]` opens the real JavaFX window, advances, and writes a PNG of every page. Each phase is reviewed from those PNGs before the next one starts.
* **Never raw ids** where a name exists; money always through `ManagerHost.money`; every action that can fail goes through `host.run` (visible message, nothing half applied).
* The legacy 8-team month keeps working (pages hide large-world-only parts); the live match window (`MatchPane`) is not touched.

## Information architecture

Left navigation, top bar, content area (one page at a time):

| Page | Contents |
|---|---|
| **Dashboard** | next match card (opponent, rank/tier, form, head-to-head, **Play / Watch / Instant** buttons right here), this week's results, board goals with status, inbox highlights, finance snapshot (cash, reserve, next payments), mini ranking around your club |
| **Squad** | sortable player table (name, age, role, caller, key skills, overall, contract, wage, status); detail panel (all attributes as bars, dispositions, development, history); lineup editing (move, caller, bench swap, Apply) |
| **Training** | slots per category with steppers, per-player order table, plan history |
| **Transfers** | free agents table (filter/sort, asking wage, skill ranges, **Offer…** dialog), clubs table → their players, **Offers** table with per-row actions (withdraw / accept / complete), recent decisions |
| **Club** | contracts (soonest end first, renew action), roster actions needed, coach, sponsor, **Headquarters**, **Scouting** (department + orders by clicking players) |
| **Finances** | cash, three pots with allocation editor and sum check, upcoming payments, loans / debt decision |
| **Competition** | standings table (tier colours, you highlighted), calendar table, tournament detail (field, tables, series), invitations with Decline |
| **Reports** | last tournament report, board goals history, club history database queries |
| **Inbox** | derived messages grouped by category |

Top bar: club name · rank/tier · cash · "Season s · Week w/26" · phase, the **Continue** button whose label always names the next decision, save status. Footer: error line.

## Phases (each: build → screenshots → review → commit)

1. **Foundation.** `ui.css` (dark theme tokens, cards, tables, buttons, KPI tiles), `Ui` helper (card, kpi, heading, table builders, dialogs), `Page` interface, `Shell` (nav + top bar + content + footer), `ManagerApp` switched to the shell with the existing panes as temporary pages. *Done when:* the app runs, every old page is reachable, screenshots show the theme.
2. **Dashboard + Competition.** New `DashboardPage`, `CompetitionPage` (tables instead of text areas). Match modes move onto the dashboard card.
3. **Squad.** `SquadPage` with table + detail + lineup.
4. **Transfers + Club.** Tables, offer dialog, per-row offer actions, contracts with renew, coach, HQ and scouting merged into **Club**.
5. **Finances + Training.** Allocation editor, payments table, loan decision card; training restyled.
6. **Flow polish.** New-career and load dialogs (club list with rank/tier/strength), season-end screen (summary, board goals, bonuses, Start next season), game-over screen, background-play progress in the top bar, keyboard shortcuts (Space = Continue).
7. **Verification.** Screenshot tour of a full season incl. a real-engine Instant series; updated desktop smoke checks (`managerDesktopSmokeCheck`, `largeWorldDesktopSmokeCheck`); full suite; docs; merge.

## Acceptance
Owner can: start a career, understand the state of the club from the dashboard alone, set lineup/training/finances, buy and sell players through tables and dialogs, play or watch a series from the dashboard, read the result, finish a season and start the next — without typing an id or reading a text dump. Human acceptance remains the owner's.
