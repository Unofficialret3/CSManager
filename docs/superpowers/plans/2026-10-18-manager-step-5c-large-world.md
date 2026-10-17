# Step 5C — Large World, Ranking, Calendar and Tournaments Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans (inline). Steps use checkbox syntax. Supersedes Part C (Tasks 15–19) of `2026-10-16-manager-step-5-persistence-economy-world.md`.

**Goal:** 50 teams in five rank-based tiers, ranking with a 1000 cap, a 26-week season (3-week break, 20 tournament weeks, 3-week Major) with standard/big/Major tournaments, invitations, prize tables, value-based fees, a free-agent surplus and a full match/stat history in SQLite.

**Spec:** `docs/superpowers/specs/2026-10-18-manager-step-5c-world-calendar-design.md` (file name `2026-10-18-manager-step-5-world-calendar-design.md`); owner approved all numbers on 2026-10-18.

## Global Constraints
- Determinism: one RNG per match; manager randomness only via `SeedDerivation` domains; no `HashMap`/`HashSet` in decision code; no wall-clock in decisions.
- Legacy 8-team, 4-week mode (`prototype-v1.json`) keeps working byte-identically: every change is opt-in through `PrototypeRules.world()` being present.
- `engine` is untouched. Every public type/method has Javadoc (see CLAUDE.md).
- Real engine for every series in the product; tests use a fast deterministic `SeriesPlayer` stub where the engine is not the subject.
- Tests are named for behaviour; the full suite stays green at every commit (run full suite at the end of each part).

## Review Focus
- A club booked in two tournaments of one week must never be invited to overlapping blocks; a declined invitation must be replaced inside the same tier first.
- Ranking: leader at the cap, loser at 0, equal points, duplicate results, ordering stability after many results.
- Swiss pairing with odd record groups and no legal pairing without a rematch.
- Major seeding stays frozen while the ranking changes during the Major.
- Prize payouts always sum to the pool; ties share equally; remainders go to the winner.
- A 50-club AI market round stays within the time limit; save/load of a 50-club career stays within the limit.

## Part C1 — rules, ranking, players (Task 16)
### Task 16a: `WorldRules` card and `PrototypeRules.world()`
- Create `manager/.../data/WorldRules.java`, `WorldRulesJson.java`, `data/manager/world-v1.json`; modify `PrototypeRules` (+ compat 9-arg constructor, `Optional<WorldRules> world`), `PrototypeRulesJson` (optional `world` object, schema 3), tests `WorldRulesTest`.
- [ ] Red: card round-trips strictly (unknown/missing fields rejected), bundled card has 50 teams / 26 weeks / tier sizes 10 / pools from the spec, legacy card unchanged and `world()` empty.
- [ ] Implement; green; commit `feat(manager): add world rule card`.
### Task 16b: Ranking v2
- Modify `RankingRules` (+cap, +stable, +spread bounds), `RankingTable` (order list, cap/floor/loser≥1, `initialSpread`), `RankingCodec`, tests `RankingV2Test` (legacy `RankingTest` untouched).
- [ ] Red: leader at 1000 never exceeds it and the loser still loses ≥ 1; loser at 0 stays 0; equal points keep the previously leading team ahead; duplicate result is a no-op; initial spread 1000→100 by strength then club ID; round-trip through codec.
### Task 16c: 50-team world, potential, free agents
- Modify `WorldGenerator` (world mode: 50 clubs, `generator world-generation-v2`), `ProspectGenerator` (free agents v2: 20, ages 16–34), `PotentialModel` (new: talent bonus to soft targets, higher for extras), `DevelopmentState.reference` hook, `WindowService` (top-up from rules), tests `LargeWorldGeneratorTest`, `PotentialModelTest`. Legacy goldens unchanged.
### Task 16d: Player value, trophies and fees
- Create `transfer/PlayerValue.java`; `AiRosterPlanner.sell`/`answerTransfers` use value-based fee; trophies derived from archived tournaments; tests `PlayerValueTest`.
### Task 16e: Scale AI market to 50 clubs
- `AiRosterPlanner` candidate index (sorted free-agent list reused per round); test `LargeWorldMarketTest` with measured time printed.

## Part C2 — tournaments (Task 17)
### Task 17a: Fixture stage/bestOf, TournamentState kinds
### Task 17b: Standard 12-team format (Swiss groups + playoffs)
### Task 17c: Big 16 and big 24, Major with three Swiss phases
### Task 17d: Prize tables and placements
Each: pure unit tests with scripted winners (`TournamentFormatTest`, `SwissTest`, `MajorFormatTest`, `PrizeTableTest`).

## Part C3 — calendar (Task 18)
### Task 18a: `TierService`, `CalendarPlanner` (blocks, rotating rest, big events)
### Task 18b: `InvitationService` (field composition, availability, replacement chain, seeding snapshot)

## Part C4 — season integration (Task 19)
### Task 19a: SeasonState/Coordinator multi-tournament weeks, break weeks, per-week development close, invitations and `DeclineInvitation`
### Task 19b: Finance (prize via tables, wage weeks), sponsors by rank, ranking cap wiring
### Task 19c: Career runner + `SeriesPlayer` stub, AI market cadence, persistence codecs/schema, `LargeWorldIntegrationTest`

## Part C5 — history database (Task 20)
### Task 20: schema v3 (series, map results, player stat lines, trophies, ranking history) + `CareerHistoryQueries`

## Part C6 — viewer and acceptance (Tasks 21–22)
### Task 21: team choice at start, calendar/invitations pane, tournament pane for new formats
### Task 22: money calibration sweep, two-season acceptance, `docs/manager/STEP-5C-ACCEPTANCE.md`, roadmap/README updates
