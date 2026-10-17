package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.data.WorldRules;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Tiers of the large world: consecutive blocks of the current ranking, tier 0 (S) first. A tier is a tool for invitations and prizes, never a separate match strength. */
public final class Tiers {
    /** Statics only. */
    private Tiers() { }
    /** Finds the tier of a club.
     * @param ranking current ranking
     * @param rules world rules with the tier size
     * @param club ranked club
     * @return tier index, 0 = S
     * @throws IllegalArgumentException if the club is not ranked
     */
    public static int tierOf(RankingTable ranking,WorldRules rules,ClubId club) {
        var ordered=ranking.ordered();
        for(int i=0;i<ordered.size();i++)if(ordered.get(i).club().equals(club))return Math.min(rules.tiers()-1,i/rules.tierSize());
        throw new IllegalArgumentException("Unranked club "+club.value());
    }
    /** Lists the clubs of a tier in ranking order.
     * @param ranking current ranking
     * @param rules world rules with the tier size
     * @param tier tier index, 0 = S
     * @return clubs best first
     * @throws IllegalArgumentException if the tier does not exist
     */
    public static List<ClubId> clubsOf(RankingTable ranking,WorldRules rules,int tier) {
        if(tier<0||tier>=rules.tiers())throw new IllegalArgumentException("No such tier");
        var ordered=ranking.ordered();int from=tier*rules.tierSize(),to=tier==rules.tiers()-1?ordered.size():from+rules.tierSize();
        return ordered.subList(from,to).stream().map(RankingEntry::club).toList();
    }
    /** Display name of a tier.
     * @param tier tier index
     * @return "S" for 0, otherwise "Tier n"
     */
    public static String name(int tier) { return tier==0?"S":"Tier "+tier; }
}
