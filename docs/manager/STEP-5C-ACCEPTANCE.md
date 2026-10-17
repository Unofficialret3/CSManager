# Manager Step 5C acceptance — large world, calendar, tournaments, history (technical evidence)

Status on 2026-10-18: a 50-club career with tiers, the 26-week calendar, standard/big/Major
tournaments, invitations, prize tables, hidden potential, value-based fees and a played-history
database is implemented and passes its automated checks. This is **technical evidence only**:
no human acceptance of the screens or of the feel of the economy, and the real-window checks
could not be run in the build environment (no display session). Spec:
[world, calendar, tournaments](../superpowers/specs/2026-10-18-manager-step-5-world-calendar-design.md);
plan: [Step 5C](../superpowers/plans/2026-10-18-manager-step-5c-large-world.md).

## What exists

* **Rules** — `data/manager/world-v1.json` (`PrototypeRulesJson.bundledWorld()`): 50 teams, five tiers
  of ten, 26 weeks, two blocks, pools. The 8-team four-week card is unchanged and still the code path of
  all earlier tests. Large-world market rules: `data/manager/transfers-world-v1.json`.
* **Ranking** — whole points, cap 1000, loser always loses ≥ 1 (never below 0), equal points keep the
  earlier order, start spread 1000 → 100 by team strength. Tiers are the consecutive blocks of the current ranking.
* **Calendar** (`calendar/`) — 3 break weeks, 20 tournament weeks (≤ 4 tournaments, one tier resting in
  rotation, adjacent tiers in different blocks), S big events every fourth week (16 and 24 teams alternating),
  lower-tier big events in most other weeks, then the 3-week Major.
* **Tournaments** (`tournament/`) — standard 12 (two Swiss groups of 6, three BO1 rounds, top 3 advance, owner bracket,
  BO3, final BO5), big 16 (playoffs) and 24 (four Swiss groups, bye bracket), Major (three 16-team Swiss phases to 3 wins/losses,
  BO3 for deciding matches, 8-team playoffs seeded 3-0 against 3-2), prize tables that add up to the pool to the cent,
  per-series length (BO1/3/5) carried by the fixture into the engine format.
* **Invitations** — random inside the tier one week ahead, guests always, no entry fee, clubs booked in an overlapping
  block skipped, a declined seat goes to the next club of the tier (then lower tiers) and inherits the seed slot; the human
  club declines through `SeasonCommand.DeclineInvitation`.
* **Asked wage** — a player asks his skill wage **plus 4 % per title point** (a Major counts three, at most 10 points) and the signing club's rank changes it from **−10 % (best club) to +15 % (worst club)**, linear by ranking position; one rule for the human and the AI clubs, renewals and opening contracts. The Transfers tab shows what each free agent asks. Titles are entered the moment a final is decided and are saved with the career.
* **Players and market** — hidden potential (headroom on the soft development targets, larger for the young and for free
  agents), 20 free-agent extras aged 16–34 with a top-up at every window after retirements, value-based AI sale fees
  (wage, skill, age, titles), a steep wage curve (+11 % per skill point above 60), and the title and club-rank effects on the asked wage.
* **History** (`persistence`, schema 2) — per series, per player and series **every `MatchStatistics` field**, tournament
  placements with prize, titles; `CareerHistory` answers a player's whole career, titles, head-to-head, prize money.
  Contracts and fee-bearing moves are answered by the existing `CareerQueries`.
* **Viewer** — new-career dialog with the 50 clubs by start rank and tier, Calendar tab (all tournaments, field, Swiss
  tables, series, invitations with Decline), History tab, Season tab with tier markers, report tab for the tournaments the club played.

## Verification

* Full `./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` — result line at the end of this file.
* `TournamentFormatTest`, `PrizesTest`, `TournamentCodecTest` — every format on scripted and 30–60 random result sets: counts,
  no group rematch, 3-0 teams on opposite halves, BO length, placements, prize sums, lossless codec at every point of progress.
* `CalendarPlannerTest`, `InvitationServiceTest`, `TiersTest` — block clashes, rest rotation, field composition, replacement chain.
* `RankingV2Test` — cap, floor, tie rule, duplicates, 500 random results, codec round trip.
* `LargeWorldSeasonTest` — one whole season (72 tournaments, 1,811 series) with the deterministic stand-in: ≤ 4 tournaments a week,
  no club booked twice in a block, all pools paid to the cent, titles, per-week development, compact replays.
  `LargeWorldCareerTest` — invitations a week ahead and a decline; two seasons with carry-over.
* `LargeWorldSaveTest`, `LargeWorldResumeTest`, `CareerHistoryTest` (persistence) — a mid-season career saves and loads
  identically, a saved-and-loaded career finishes **exactly** like the uninterrupted one, history rows agree with the state.
* `LargeWorldControllerTest` (viewer) — the controller through the break weeks, a decline, and the first series of a tournament
  week **on the real engine** (a BO1 group series, one map decides).
* `WageContextTest` — the club factor runs −10 % to +15 %, titles +4 % per point capped at ten, legacy cards unaffected, the preview enforces the club-aware minimum, opening contracts follow the curve.
* `LargeEconomyCalibration` (opt-in, `CALIBRATE=true`, `SEASONS`, `SEEDS`, `SEED_FROM`) — the economy sweep below.

## Measurements

* **Economy, bundled world card with the title and club-rank wage effects, 16 seeds × 6 seasons (stand-in for the series results): 16 / 16 careers played all six seasons, 1 AI reboot in total (seed 1), every tier ended in profit.**
  Median cash after six seasons per tier (seeds 1–8; seeds 9–16 finished without a collapse or reboot): S 7.3–11.1 M €, Tier 1 3.1–5.0 M €, Tier 2 2.1–4.6 M €, Tier 3 1.1–3.5 M €, Tier 4 2.0–3.0 M €; lowest club cash ≥ 0.33 M €.
  With the first parameter set for the new wage rules (skill part 7,500 per point) 6 of 8 seeds collapsed in seasons 4–6 because mid-table clubs ran out of cash and the AI repair ladder stalled; the skill part was lowered to 6,400 (base 90,000) and a club that still cannot field five players after all rounds is now restarted as the last resort.
  Before any calibration (linear wage curve, absolute sponsor ranks, 300 k € opening cash) the same world collapsed in season 1 week 8 with 25–135 reboots.
* Time with the stand-in engine: about 20–25 s of CPU per season (1,800 series) after the linear validation fix; before it a season took
  up to 3 minutes in later seasons because the training-order history was checked quadratically.
* **Real engine:** only the controller test above ran real series. A season has about 1,900 series; the earlier measurement of
  100 s per 28 shortened series would mean roughly 2 hours single-threaded per season. Not optimised (owner decision; see "Optimisation later").
* Savegame: save 0.17 s mid-season and 0.35 s at season end (1,811 series, hot document 1.9 M characters); **load 3.5 s at season end**
  (the proposed limit of 2 s is not met; the time is the hash verification of every series snapshot, now parallel and done once).
  File size after one season: 64 MB.

## Owner decisions — where they live

| Decision | Where |
|---|---|
| 50 teams, tiers by current ranking, choose a club | `world-v1.json`, `Tiers`, `ManagerApp` dialog |
| Cap 1000, loser ≥ 1, stable ties | `RankingTable`, `RankingV2Test` |
| 12-team event, Swiss groups, bracket, no third place | `TournamentFormats`, `TournamentFormatTest` |
| Big 16/24, Major phases and seeding frozen | `TournamentFormats`, `InvitationService`, `CalendarPlanner` |
| Blocks, ≤ 4 per week, rest rotation, Major pauses all | `CalendarPlanner`, `CalendarPlannerTest` |
| Random invitation inside the tier, guests, decline/replace | `InvitationService`, `SeasonCommand.DeclineInvitation` |
| Pools, 60 % winner, shares by finish | `Prizes`, `PrizesTest` |
| Potential, 20 extras, value-based fees, trophies | `PotentialModel`, `ProspectGenerator`, `PlayerValue`, `Trophy` |
| History of every series and player stat | `HistoryWriter`, `CareerHistory` |

## Proposals and deviations to confirm

* Lower-tier pools, the 16/24/Major prize shares, the lower-tier big-event cadence (Tier 1–4 in turns), the Tier→block assignment
  (S, T2, T4 weekend), the 24-team bye bracket, Swiss pairing details and the sale fee (8 wages × skill × age × titles) are my proposals.
* **Money is rescaled, not just scaled:** startup cash 1.5 M €, sponsors ×10 and spread by ranking percentile, wage curve 11 % per point,
  because the linear legacy wage with the owner's pools could not keep Tier 3–4 clubs solvent. All of it sits in two cards and can be tuned.
* Hidden potential applies to the large world only; the 8-team legacy world keeps its development numbers so that earlier evidence stays valid.
* History is per series (not per map): `MatchStatistics` aggregates a series, and no per-map statistics are produced.
* AI clubs never decline invitations; only the human club does.

## Not done / open

* The real-window checks (`largeWorldDesktopSmokeCheck`, `managerDesktopSmokeCheck`) need a desktop session; the former compiles, neither was run here.
* Optimisation later: the real engine for ~1,900 series per season (parallel background series across matches is allowed by the determinism rules and
  not built yet), the 3.5 s load, 64 MB per season file.
* Human acceptance of calendar, invitation and history screens and of the money feel.

## Result of the full run

`./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` on 2026-10-18: **BUILD SUCCESSFUL**, 1,571 tests, 0 failures, 1 skipped (the opt-in economy calibration).
