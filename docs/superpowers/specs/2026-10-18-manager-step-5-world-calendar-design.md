# Step 5C — large world, ranking, calendar and tournaments (design)

Status: **owner decisions collected 2026-10-18; spec awaits a final owner read before Task 16 starts.** Items marked *(proposal)* are my concrete numbers for things the owner left to me; everything else is an owner decision. Mirrored in `roadmap2manager.md` §2.C.

## 1. World, tiers and ranking
- **50 teams.** Tiers follow the *current* ranking directly (no separate strength): rank 1–10 = S, 11–20 = T1, 21–30 = T2, 31–40 = T3, 41–50 = T4. Tiers update after every completed official series. A tier is only an invitation and prize tool.
- **Human club:** chosen from the 50 at career start (creating a new team comes later).
- **Ranking points (whole numbers).** One BO series is one ranking event.
  - Start: spread evenly from 1000 (strongest team by mean of its top-five attributes) down to 100 (weakest); ties by club ID.
  - A series moves points from loser to winner, Elo-style: about 60 points for an even matchup, more for an upset, less for an expected win *(proposal)*.
  - **Cap:** no team may exceed 1000. A leader at 1000 gains nothing more, **but the loser still loses at least 1 point** if it has any, so the total is not strictly conserved at the cap. Points never go below 0.
  - **Order:** a team passes another only with strictly more points; on equal points the team that was ahead before stays ahead (stable order). Initial ties: strength, then club ID.
- Prize money and ranking points stay separate outcomes.

## 2. Calendar
- **26-week season.** Weeks 1–3 are a break that doubles as the transfer window (also at the very start of a career). Regular tournaments run in weeks 4–23, the Major in weeks 24–26 (one phase per week). After the Major the next 3-week window begins.
- **Blocks.** Every week has two blocks; block A is the weekend. Each tournament occupies one block; a team plays at most one tournament per block, so **two per week is allowed**. Proposed tier→block assignment: S, T2, T4 = A; T1, T3 = B, so adjacent tiers never share a block.
- **At most 4 tournaments run in the world each week** (4 × 12 = 48 slots for 50 teams): one tier rests per week, rotating. Weeks without a tournament still book wages.
- **Major pauses everything** for all teams.
- A team already booked in an overlapping block is skipped by the invitation draw.

## 3. Tournaments
### Standard tournament (12 teams)
- Field: 8–10 teams of the host tier, up to 1 from the tier above, 1–2 from the tier below (S has no tier above and T4 no tier below: the missing guest slots come from the adjacent tier). **Guests are always invited** so teams can earn more, survive rough patches and gain bigger ranking jumps.
- Two groups of 6, seeded snake-style by the frozen ranking. **Swiss system per group, 3 rounds, BO1**, no rematches, pairing by record. Top 3 per group advance (ties: Buchholz, then seed).
- Playoffs (BO3, final BO5): group winners go straight to the semifinals. A2 vs B3, winner plays B1; B2 vs A3, winner plays A1. No third-place match; semifinal losers share 3rd/4th.
- Series count: 18 group + 5 playoff = **23**.
### Big tournaments (replace the standard events of the two most affected tiers, i.e. those supplying most participants)
- **16-team playoff only** (S and T1 together): seeds 1 v 16 and so on, BO3, final BO5; 15 series.
- **24-team:** 4 groups of 6 (Swiss, 3 rounds, BO1), top 3 per group → 12 teams; the 4 group winners get a bye, the other 8 play a first round, then quarterfinals, semifinals, final *(proposal)*.
- About monthly in the S tier; lower tiers get big events too (rotating, roughly every 6th week *(proposal)*) so teams can climb.
### Major (32 teams = ranks 1–32, seeding frozen one week before phase 1)
- Phase 1: ranks 17–32 (16 teams), Swiss to 3 wins / 3 losses (BO1; elimination and advancement matches BO3). 8 teams advance (3-0, 3-1, 3-2).
- Phase 2: those 8 + ranks 9–16, same Swiss. Phase 3: those 8 + ranks 1–8, same Swiss.
- Playoff of the final 8, seeded by record, then Buchholz, then frozen seed: 1 v 8, 4 v 5, 2 v 7, 3 v 6 (3-0 vs 3-2). The two 3-0 teams are on opposite halves and can meet earliest in the final. BO3, final BO5.
- Swiss pairing: round 1 seed *i* vs *i+8*, later rounds by equal record (best vs worst seed), no rematches *(proposal)*.
- Ranking changes during the Major never alter its seeding.
### Invitation, sign-up, seeding
- No entry fee. Invitation day = sign-up close = 7 days before start. Invitations are drawn **randomly within the tier** (deterministic from the career seed and tournament ID). A human club accepts or declines (declining forgoes the income, no penalty). A declined or unfilled slot goes to the next not-yet-invited team of the same tier, then to the next lower tier.
- Seeding is fixed 7 days before the start from the then-current ranking.
### Prize money
Pool shares by finish (equal finishes share equally):
- 12-team: winner 60 %, finalist 15 %, semifinal losers 6 % each, quarterfinal losers 3 % each, six group exits about 1.17 % each.
- 16-team *(proposal)*: 60 / 14 / 5 each semi loser / 2.5 each quarter loser / 0.75 each round-of-16 loser.
- Major *(proposal)*: 60 / 14 / 5 each semi loser / 2.5 each quarter loser / 0.4 each phase-3 exit / 0.2 each phase-2 exit / 0.15 each phase-1 exit.
- Rounding remainders go to the winner. Tables live in a versioned rule file.
Pools (owner: Major 2 M, S big 1.5 M, S standard 1 M; lower tiers *(proposal, adjustable)*): T1 500 k standard / 800 k big; T2 250 k / 400 k; T3 120 k / 200 k; T4 60 k / 100 k.
**Money scale:** these pools are ~25× today's season pool, so wages, start cash and sponsors get one global scale factor, calibrated with the economy sweep harness (6 seasons × 16 seeds must stay ≥ 90 % survival, no mass reboots).

## 4. Players and market
- **Free agents:** pool 20 extras *(owner)*, ages 16–34 (older ones are veterans without a team). They may demand more than the minimum wage when skill and potential justify it.
- **Hidden potential for every player** (including the existing 8-team world) affects development; drawn from a separate seed domain so existing generated attributes and golden hashes are unchanged. Opponents see only a scouted estimate; it is not a guaranteed ceiling and not a second match stat. The 20 extras may have higher potential than some starters.
- **Asked wage (owner, 2026-10-18):** a player does not ask for his skill alone. The skill wage is raised by his titles (**+4 % per title point, a Major counting three, at most 10 points = +40 %**: a proven player asks more) and changed by the rank of the signing club (**−10 % for the best-ranked club up to +15 % for the worst, linear by ranking position**: a good team attracts players, a weak one pays extra). The same rule applies to the human club, the AI clubs, renewals and the opening contracts; the Transfers tab shows what each free agent asks.
- **Player value** = f(wage, skill, age, trophies won) *(formula to calibrate)*; used for AI-to-AI sale fees (replaces the flat 4-weeks-of-wage fee).
- Current generation, for reference: club players draw each of the 10 attributes independently in 50–80 (ages 18–28, personality 50/50/50); starting free agents 45–75 (ages 20–32); prospects 35–65 (16–20); window top-ups 45–75 (22–33).

## 5. History database (schema v3)
Everything is recorded locally in SQLite (test databases stay local and git-ignored): per series (teams, maps, result, tournament, stage), per map result, **one stat line per player per map with all `MatchStatistics` fields**, trophies, transfers/contracts history, ranking history. No round-by-round event store; replays rebuild from seed and setup. Queries give a player's career: stats, trophies, transfers.

## 6. Cost
Real engine for every series (owner decision). Rough budget: 20 weeks × 4 tournaments × 23 series ≈ 1,900 series + big events + Major ≈ 2,100 per season; the earlier measure of 100 s per 28 shortened series ≈ 2 h single-threaded, less when parallelised across matches. To be re-measured in Task 16 with full-length series; optimisation (LOD) is deferred and noted in `roadmap2manager.md`. Limits to test: one AI market round < 5 s, one save/load < 2 s.

## 7. Effect on the plan (`2026-10-16-manager-step-5-persistence-economy-world.md`)
- **Task 16** (world size): 50 teams, rank-based tiers, ranking points, hidden potential, 20 extra free agents aged 16–34, value-based fees, global money scale; golden hash of the 8-team world must not change.
- **Task 17** (calendar): blocks, rotating tier rest, standard/big/Major formats incl. Swiss, frozen seeding, invitation draw; **no entry fee**.
- **New task:** history DB v3 (series, maps, player stat lines, trophies) with career queries.
- **Task 18** (viewer): calendar, invitations, accept/decline, team choice at start; **Task 19** (acceptance): two seasons of the large world with save/load in the middle, economy invariants, replays, two processes byte-identical.
