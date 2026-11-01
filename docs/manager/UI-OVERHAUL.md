# Manager UI overhaul — the playable shell (technical evidence)

Status on 2026-10-31. Plan: [manager UI overhaul](../superpowers/plans/2026-10-31-manager-ui-overhaul.md). Start it with `./gradlew :viewer:managerRun`. This replaces the prototype tab dump; **no rule, state, engine, save or journal changed** — every action still goes through `ManagerController`. Human acceptance of look and feel is the owner's.

## What the player sees
* **Frame:** left navigation (with red badges for things that need attention), top bar with club name, rank and tier, cash, season/week and phase, save status, and one **Continue** button whose label always names the next decision. Dark theme in `ui.css`.
* **Dashboard:** what happens next with the **Control / Watch / Instant** buttons right on it (opponent rank, tier, form, head-to-head, caller), your latest series, board goals with status badges, messages, money, and the standing around your club. After a season it shows the board bonus paid and offers the next season.
* **Squad:** all players in one table (slot, name, age, skills, overall, wage, contract), a detail card with skill bars, playstyle, contract, form and map knowledge, and lineup editing (move, caller, swap with bench, apply, reset).
* **Training:** the existing slot and per-player target controls in cards.
* **Transfers:** free agents (search, estimates, asking wage, **live verdict** of the offer), other clubs' players with a buy form, **Offers** table with per-row buttons (withdraw, accept sale, player agrees, complete) and recent decisions.
* **Club:** contracts with renewal and live verdict, coach hire/release, sponsor, scouting (search players, order, running orders, what you know) and the headquarters.
* **Finances:** cash, after-next-week, due, reserve; the three pots with a sum check and a bar; payments table; loans; the debt decision card.
* **Competition:** standings with tier filter (your club highlighted, points since start) and the calendar with tournament details and invitations.
* **Inbox:** derived messages with an Open button to the right page. **Reports:** tournament report (placement, prize, series, player statistics) with the **Open next week** button, season summary, history database.
* **New career:** seed field and a club table (rank, tier, points, squad rating).

## How it was checked
* `./gradlew :viewer:uiShots [-PuiShotsDir=… -PuiShotsWeeks=n -PuiShotsPlay=n]` opens the real window and writes a PNG of every page (and plays real series in Instant mode for the play-through shots); every page was reviewed from those images.
* `largeWorldDesktopSmokeCheck` (50 clubs: break weeks, invitation and decline, every page opens without an error, history) and `managerDesktopSmokeCheck` (a whole legacy month with the real engine in Control, Watch and Instant, Major seeding, reports, savegame round trip, a rescuing loan and a game over) both **pass** against the new shell.
* `./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc`: see the end of this file.

## Not done / open
* Player names are generated placeholders ("Player 191", "Club 39").
* The live match window was not redesigned. The new-career dialog was not screenshotted (it blocks the FX thread); its table follows the same components.
* Board goals: the rank goal is counted as on track during the first half of the season, then at risk until met.

## Result of the full run

`./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` on 2026-10-31: **BUILD SUCCESSFUL**, 0 failures.

## Match window (2026-11-01)
The live match window got the same look: a scoreboard with team names and series score, the map and round line, a state badge (Playing / Waiting for your decision / Finished) and the result sentence; grouped controls (Play, Step, speed, Make decision, auto-accept; replay tools on a second row; Restart on the right); a resizable map in your team's view with a colour legend; your team's money and equipment and the final statistics with gamertags and club names instead of `manager_a player 3`; debug options folded away. Decisions (veto, side, buy, tactic) use the same theme and gamertags. No engine, session or rule changed (the full-match check reproduces the same event hash).

## Round 3 (2026-11-01): findings from the first playing session
* **Sell your own player** — Squad page, "Sell…" (bench players only; a starter must be swapped out first): lists the AI clubs that can pay, with the fee (the same value-based fee AI clubs ask for their own players) and the wage they offer, and completes offer, both consents and transfer in one step (`SaleService`, `ManagerController.sellPlayer`). Only in the transfer window.
* **Player profile** — double-click a player in Squad, Transfers, Club (contracts, scouting), match reports or a profile table, or press "Open profile" in the Squad detail: skills (exact for your players, scouting estimates for others), **potential** (a range of the overall he can grow towards; for your players ±4, for others as wide as your scouting knowledge), contract, every series he played with K/D/A, ADR and rating, titles and the history database text (`PlayerProfileView`). The Squad table has a "Pot." column.
* **Match reports** — click a series in "Your latest series" (Dashboard), the Reports page or a profile: result, both scoreboards and, for your own series, the map veto and side choices from the recorded replay (`SeriesReportView`).
* **Veto preferences** — Club → "Map veto": mark maps "Always ban" or "Prefer to pick", ordered by priority. Used for Watch and Instant series and as the suggested choice in Control (`MatchSession.setVetoPolicy`; the choice is recorded as an explicit one, so replays reproduce it). Saved with the career (`SetVetoPreferences`).
* **Tournament picture** — Dashboard card "Your tournament" while your club plays one: your Swiss group with W–L and the knockout rounds as columns; click a finished series for its report (`BracketView`, `BracketPane`).
* **Background load** — a series week now simulates on at most 4 threads (half the cores) at slightly lower priority, so a fanless laptop is not driven to full load for minutes.

### About the crash while scouting
The macOS panic report of 2026-11-01 16:49 reads "SOCD report detected: (iBoot async abort)" with an AMCC (memory-controller) error: a hardware/firmware-level fault of the machine, not an exception of the game. Ordering a third scout at level 1 is refused with a normal message ("Every scouting slot is busy"), which was reproduced in the controller and in the real window without any hang; memory stayed under 1 GB over a whole first tournament. If it recurs, run Apple Diagnostics (hold the power button at start-up, then ⌘D) and keep macOS updated.
