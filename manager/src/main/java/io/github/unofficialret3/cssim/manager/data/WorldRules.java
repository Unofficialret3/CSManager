package io.github.unofficialret3.cssim.manager.data;
import java.util.List;
/** Rules of the large world: five rank-based tiers, the 26-week calendar, ranking limits, free-agent surplus and prize pools.
 * Every number is an owner-approved proposal that can be tuned later; the legacy eight-team card has none of this.
 * @param schemaVersion supported version, currently 1
 * @param tiers number of tiers, S first
 * @param tierSize clubs per tier; tiers are consecutive ranking blocks of this size
 * @param breakWeeks transfer break at the start of every season
 * @param tournamentWeeks weeks with regular tournaments between the break and the Major
 * @param majorWeeks weeks the Major lasts at the end of the season
 * @param maxTournamentsPerWeek most tournaments running in the whole world in one week
 * @param tierBlocks block of each tier's tournaments, 0 = block A (weekend), 1 = block B
 * @param standardTeams participants of a standard tournament
 * @param rankingCap highest ranking value any club may reach
 * @param rankingBottomStart starting value of the weakest club; the strongest starts at the cap
 * @param freeAgentExtras free agents the market is topped up to at every window
 * @param freeAgentMinAge youngest generated free agent
 * @param freeAgentMaxAge oldest generated free agent; the oldest are veterans without a team
 * @param moneyScale factor by which the legacy money numbers of the card were multiplied
 * @param majorPoolCents prize pool of the Major
 * @param standardPoolCents prize pool of a standard tournament per tier
 * @param bigPoolCents prize pool of a big tournament per tier
 */
public record WorldRules(int schemaVersion,int tiers,int tierSize,int breakWeeks,int tournamentWeeks,int majorWeeks,int maxTournamentsPerWeek,List<Integer> tierBlocks,int standardTeams,
                         int rankingCap,int rankingBottomStart,int freeAgentExtras,int freeAgentMinAge,int freeAgentMaxAge,int moneyScale,
                         long majorPoolCents,List<Long> standardPoolCents,List<Long> bigPoolCents) {
    /** Copies lists and validates ranges.
     * @throws NullPointerException if a list is null
     * @throws IllegalArgumentException if the version is unsupported or a value is out of range
     */
    public WorldRules {
        tierBlocks=List.copyOf(tierBlocks);standardPoolCents=List.copyOf(standardPoolCents);bigPoolCents=List.copyOf(bigPoolCents);
        if(schemaVersion!=1||tiers<2||tierSize<8||breakWeeks<0||tournamentWeeks<1||majorWeeks<1||maxTournamentsPerWeek<1||maxTournamentsPerWeek>tiers||tierBlocks.size()!=tiers||tierBlocks.stream().anyMatch(b->b<0||b>1)
            ||standardTeams!=12||rankingCap<2||rankingBottomStart<0||rankingBottomStart>=rankingCap||freeAgentExtras<0||freeAgentMinAge<16||freeAgentMaxAge<=freeAgentMinAge||freeAgentMaxAge>45||moneyScale<1
            ||majorPoolCents<0||standardPoolCents.size()!=tiers||bigPoolCents.size()!=tiers||standardPoolCents.stream().anyMatch(p->p<0)||bigPoolCents.stream().anyMatch(p->p<0))
            throw new IllegalArgumentException("Invalid world rules");
    }
    /** Counts the clubs of the world.
     * @return tiers times tier size
     */
    public int teams() { return tiers*tierSize; }
    /** Length of a season.
     * @return break, tournament and Major weeks together
     */
    public int seasonWeeks() { return breakWeeks+tournamentWeeks+majorWeeks; }
    /** First week with a tournament.
     * @return one-based week after the break
     */
    public int firstTournamentWeek() { return breakWeeks+1; }
}
