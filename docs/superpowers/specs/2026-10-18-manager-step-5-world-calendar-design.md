# Step 5C — large world, calendar, tiers (design proposal, needs owner approval)

Status: **proposal; Task 16 does not start until the open questions are answered.** Every number is a review proposal.

## Owner input so far
- 50 teams in five tiers: **8 S, 8 tier 1, 10 tier 2, 12 tier 3, 12 tier 4**.
- Tier membership is not fixed: it follows the rating system (movement between tiers).
- More players than clubs need, so free agents without transfer fee always exist (implemented in 5B: window top-up to `freeAgentPool`; to be scaled with the world).

## Proposal
1. **World**: 50 clubs × 5 starters + bench; initial tier by starting rating (best 8 → S, next 8 → T1, 10 → T2, 12 → T3, 12 → T4). Free-agent pool target scales with club count (proposal: 1 per 2 clubs ≈ 25, minimum 24).
2. **Tier movement**: at season end, clubs are re-ranked by the rating table; the tier sizes stay 8/8/10/12/12. Proposal: rank-based re-sorting with a hysteresis band (a club moves only if it is more than N ranks beyond the border) to avoid yo-yo.
3. **Calendar**: 26-week season. Each tier has its own tournament series; S-tier events pay most and are invitation-only by ranking; lower tiers allow voluntary entry with a fee.
4. **Capacity**: one tournament per club per week (training/load conflict from roadmap §2); weeks without a tournament still book wages.
5. **Cost**: measured 100 s per 28 engine series. A 50-team season must fit a stated budget, which limits tournament sizes (see questions).

## Open questions for the owner (answer these before Task 16)
1. **Movement rule**: strict re-sort of all 50 by rating each season, or promotion/relegation of a fixed number per border (e.g. 2 up / 2 down), or a hysteresis band? What counts as "rating": current rating table points only, or a decayed multi-season rating?
2. **Tier meaning**: do tiers separate *who plays whom* (own tournaments per tier) or only prize money/sponsor level? Can a lower-tier club be invited to a higher-tier event?
3. **Tournament formats per tier**: participants 8 or 16, group stage or knockout only, best-of per round? Which tier gets the Major, and who qualifies (top N of S plus qualifiers from T1)?
4. **Season length and density**: 26 weeks as in the plan? How many events per tier per season?
5. **Simulation budget**: real engine for every series, or is a cheaper simulation allowed for AI-vs-AI matches outside the human club's tier and the Majors? (Full simulation of all events is costly: 100 s per 28 series.)
6. **Entry and fees**: voluntary entry fee level, deadline, invitation-order key (ranking, then club ID as tie-break), and may an invited club decline?
7. **Prize money and sponsors by tier**: prize pools per tier (S ≫ T4?), sponsor tiers tied to *tier* or to *rank* as now? Sponsor income must keep T4 clubs solvent (5B shows low tiers are the fragile ones).
8. **Human start**: which tier does the human club start in, chosen or assigned by rating? May the player pick a team?
9. **Free-agent surplus**: target size per club count, quality band (are surplus players deliberately weaker than club starters?), and may free agents ask for more than the minimum wage?
10. **AI-to-AI selling**: keep the current rule (fee = 4 weekly wages, buyer pays minimum wage) or introduce a value-based fee? Transfer fee budgets for 50 clubs?
11. **Save size/performance**: acceptable time limits for one AI market round and one save/load with 50 clubs (proposal: round < 5 s, save < 2 s)?
