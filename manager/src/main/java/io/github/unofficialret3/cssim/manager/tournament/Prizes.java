package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.data.WorldRules;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Splits the prize pool of a large-world tournament by finish. A class of equal finishes (for example the two semifinal losers) shares its total equally;
 * the winner receives the rounding remainder, so the payouts always add up to the pool exactly. The shares are owner decisions (12-team table) and proposals (the others). */
public final class Prizes {
    /** Basis points in a whole pool. */
    public static final long WHOLE=10_000;
    /** Statics only. */
    private Prizes() { }
    /** The share of the pool, in basis points, that a whole class of equal finishes receives.
     * @param kind tournament format
     * @return class totals in the order winner first; they add up to {@value #WHOLE}
     * @throws IllegalArgumentException for the legacy bracket, which pays from the legacy money rules
     */
    public static Map<Placement,Long> classShares(Kind kind) {
        var m=new EnumMap<Placement,Long>(Placement.class);
        switch(kind) {
            case STANDARD -> { m.put(Placement.WINNER,6000L);m.put(Placement.FINALIST,1500L);m.put(Placement.SEMIFINALIST,1200L);m.put(Placement.QUARTERFINALIST,600L);m.put(Placement.GROUP_EXIT,700L); }
            case BIG16 -> { m.put(Placement.WINNER,6000L);m.put(Placement.FINALIST,1400L);m.put(Placement.SEMIFINALIST,1000L);m.put(Placement.QUARTERFINALIST,1000L);m.put(Placement.ROUND_OF_16,600L); }
            case BIG24 -> { m.put(Placement.WINNER,5500L);m.put(Placement.FINALIST,1300L);m.put(Placement.SEMIFINALIST,1000L);m.put(Placement.QUARTERFINALIST,1000L);m.put(Placement.PLAYOFF_ROUND,600L);m.put(Placement.GROUP_EXIT,600L); }
            case MAJOR -> { m.put(Placement.WINNER,6000L);m.put(Placement.FINALIST,1400L);m.put(Placement.SEMIFINALIST,1000L);m.put(Placement.QUARTERFINALIST,1000L);m.put(Placement.PHASE3_EXIT,320L);m.put(Placement.PHASE2_EXIT,160L);m.put(Placement.PHASE1_EXIT,120L); }
            default -> throw new IllegalArgumentException("The legacy bracket pays from the legacy money rules");
        }
        return m;
    }
    /** Chooses the pool of a tournament.
     * @param rules world rules with the pools
     * @param tournament large-world tournament
     * @return pool in cents: the Major pool, or the standard or big pool of the host tier
     * @throws IllegalArgumentException for the legacy bracket
     */
    public static long poolCents(WorldRules rules,TournamentState tournament) {
        return switch(tournament.kind()) {
            case MAJOR -> rules.majorPoolCents();
            case STANDARD -> rules.standardPoolCents().get(tournament.tier());
            case BIG16,BIG24 -> rules.bigPoolCents().get(tournament.tier());
            default -> throw new IllegalArgumentException("The legacy bracket has no pool");
        };
    }
    /** Computes what every club of a finished tournament receives.
     * @param tournament finished large-world tournament
     * @param poolCents prize pool in cents
     * @return prize per club in seeding order, adding up to the pool
     * @throws NullPointerException if the tournament is null
     * @throws IllegalStateException if the tournament is not finished
     * @throws IllegalArgumentException if the pool is negative or the format is legacy
     */
    public static Map<ClubId,Long> payouts(TournamentState tournament,long poolCents) {
        if(poolCents<0)throw new IllegalArgumentException("Negative pool");
        var shares=classShares(tournament.kind());var placements=tournament.placements();
        var counts=new EnumMap<Placement,Long>(Placement.class);for(var p:placements.values())counts.merge(p,1L,Long::sum);
        var out=new LinkedHashMap<ClubId,Long>();long paid=0;ClubId winner=null;
        for(var e:placements.entrySet()) {
            Long bp=shares.get(e.getValue());if(bp==null)throw new IllegalStateException("No prize share for "+e.getValue());
            long amount=Math.multiplyExact(poolCents,bp)/(WHOLE*counts.get(e.getValue()));
            out.put(e.getKey(),amount);paid+=amount;if(e.getValue()==Placement.WINNER)winner=e.getKey();
        }
        out.put(winner,out.get(winner)+(poolCents-paid));
        return out;
    }
}
