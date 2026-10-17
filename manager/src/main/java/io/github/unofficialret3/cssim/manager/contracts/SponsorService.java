package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.ranking.RankingTable;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Signs and replaces sponsors at the start of a season from the ranking; the tier thresholds are positions among eight clubs and are scaled to the size of the world, so 50 clubs split in the same proportions. Sponsors do not depend on the match result of a single week. */
public final class SponsorService {
    /** Statics only. */
    private SponsorService() { }
    /** Computes each club's ranking position in tenths; clubs with equal rating share the average position of their group.
     * @param ranking current ranking
     * @return position tenths by club, for example 45 for a four-and-a-half
     */
    public static Map<ClubId,Integer> rankTenths(RankingTable ranking) {
        var ordered=ranking.ordered();var out=new LinkedHashMap<ClubId,Integer>();int i=0;
        while(i<ordered.size()) {
            int j=i;while(j+1<ordered.size()&&ordered.get(j+1).rating()==ordered.get(i).rating())j++;
            int tenths=(i+1+j+1)*5; // average of positions i+1..j+1, times ten
            for(int k=i;k<=j;k++)out.put(ordered.get(k).club(),tenths);
            i=j+1;
        }
        return out;
    }
    /** Ensures every club has a sponsor for a season start: a club without one gets the tier of its ranking position;
     * a club that has fallen more than the tolerance below its signing position has its sponsor replaced.
     * @param contracts current contracts
     * @param clubs the clubs of the world
     * @param ranking ranking at the season start
     * @param absoluteWeek first week of the season
     * @param rules income rules
     * @return contracts with sponsors in place; unchanged if nothing is needed
     * @throws NullPointerException if an argument is null
     */
    public static ContractState refresh(ContractState contracts,List<ClubId> clubs,RankingTable ranking,int absoluteWeek,EconomyRules rules) {
        var tenths=rankTenths(ranking);var state=contracts;
        for(var club:clubs.stream().sorted().toList()) {
            int rank=Math.max(10,(int)Math.round(tenths.get(club)*8.0/clubs.size()));if(rules.tierCents(rank)==0)continue;
            var current=state.sponsors().stream().filter(c->c.club().equals(club)&&c.effectiveAt(absoluteWeek)).findFirst();
            if(current.isPresent()&&rank<=current.get().signedRankTenths()+rules.dropToleranceRanks()*10)continue;
            current.ifPresent(c->{});
            var kept=new ArrayList<SponsorContract>();var ended=new ArrayList<>(state.endedSponsors());
            for(var c:state.sponsors()) {
                if(!c.club().equals(club))kept.add(c);
                else if(c.effectiveAt(absoluteWeek)||c.startWeek()>=absoluteWeek)ended.add(c.startWeek()<absoluteWeek?new SponsorContract(c.id(),c.club(),c.startWeek(),absoluteWeek,c.weeklyCents(),c.signedRankTenths()):c);
                else kept.add(c);
            }
            kept.add(new SponsorContract("sponsor-"+club.value()+"-w"+absoluteWeek,club,absoluteWeek,absoluteWeek+rules.sponsorWeeks(),rules.tierCents(rank),rank));
            state=new ContractState(state.active(),state.ended(),state.coaches(),state.endedCoaches(),kept,ended);
        }
        return state;
    }
}
