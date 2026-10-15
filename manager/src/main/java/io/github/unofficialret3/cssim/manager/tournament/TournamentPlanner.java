package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.ranking.*;
import java.util.*;
/** Freezes weekly draws and the rank-seeded Major without engine randomness. */
public final class TournamentPlanner {
    /** Stateless scheduling boundary. */
    private TournamentPlanner() { }
    /** Draws a regular tournament deterministically.
     * @param week week 1,2 or 3
     * @param world validated world
     * @param seed world seed
     * @return frozen bracket
     * @throws IllegalArgumentException if week is not regular
     * @throws NullPointerException if world is null
     */
    public static TournamentState regular(int week,WorldState world,long seed) { return regular(1,week,world,seed); }
    /** Draws a regular tournament of a later season; season one keeps its original seeds and identities.
     * @param seasonIndex one-based season
     * @param week week 1,2 or 3 within the season
     * @param world validated world
     * @param seed career world seed; later seasons derive their calendar seed in the {@code season-calendar-v1} domain
     * @return frozen bracket
     * @throws IllegalArgumentException if the season or week is not regular
     * @throws NullPointerException if world is null
     */
    public static TournamentState regular(int seasonIndex,int week,WorldState world,long seed) {
        if(week<1||week>3||seasonIndex<1)throw new IllegalArgumentException("Regular week must be 1-3 of a positive season");
        long planning=planningSeed(seasonIndex,seed);
        var order=new ArrayList<>(world.clubs().stream().map(Club::id).sorted().toList());
        var rng=new Random(SeedDerivation.derive(planning,"regular-draw-v1","week-"+week));
        for(int i=order.size()-1;i>0;i--)Collections.swap(order,i,rng.nextInt(i+1));return build(seasonIndex,week,false,order,planning);
    }
    /** Derives the calendar seed of a season; season one is the career seed itself.
     * @param seasonIndex one-based season
     * @param seed career world seed
     * @return planning seed for brackets and fixtures
     */
    public static long planningSeed(int seasonIndex,long seed) { return seasonIndex==1?seed:SeedDerivation.derive(seed,"season-calendar-v1",Integer.toString(seasonIndex)); }
    /** Freezes the Major from the supplied week-three ranking.
     * @param ranking official ranking at the seeding boundary
     * @param world validated world
     * @param seed world seed
     * @return immutable Major bracket
     * @throws IllegalArgumentException if ranking and world participants differ
     * @throws NullPointerException if an input is null
     */
    public static TournamentState major(RankingTable ranking,WorldState world,long seed) { return major(1,ranking,world,seed); }
    /** Freezes the Major of a given season from its week-three ranking.
     * @param seasonIndex one-based season
     * @param ranking official ranking at the seeding boundary
     * @param world validated world
     * @param seed career world seed
     * @return immutable Major bracket
     * @throws IllegalArgumentException if ranking and world participants differ
     * @throws NullPointerException if an input is null
     */
    public static TournamentState major(int seasonIndex,RankingTable ranking,WorldState world,long seed) {
        var order=ranking.ordered().stream().map(RankingEntry::club).toList();
        if(order.size()!=8||!order.containsAll(world.clubs().stream().map(Club::id).toList()))throw new IllegalArgumentException("Ranking/world mismatch");
        return build(seasonIndex,4,true,order,planningSeed(seasonIndex,seed));
    }
    /** Bracket slot indices are fixed and shared with winner advancement. */
    private static TournamentState build(int seasonIndex,int week,boolean major,List<ClubId> order,long seed) {
        var fixtures=new ArrayList<Fixture>();int[][] pairs=major?new int[][]{{0,7},{3,4},{1,6},{2,5}}:new int[][]{{0,1},{2,3},{4,5},{6,7}};
        for(int i=0;i<7;i++) {
            String prefix=seasonIndex==1?"":"s"+seasonIndex+"/";
            String name=prefix+"season-"+seasonIndex+"-week-"+week+"-"+(i<4?"qf-"+(i+1):i<6?"sf-"+(i-3):"final");
            fixtures.add(new Fixture(new FixtureId(name),SeedDerivation.derive(seed,"fixture-v1",name),i<4?Optional.of(order.get(pairs[i][0])):Optional.empty(),i<4?Optional.of(order.get(pairs[i][1])):Optional.empty(),Optional.empty()));
        }
        return new TournamentState(new TournamentId((seasonIndex==1?"":"s"+seasonIndex+"/")+"season-"+seasonIndex+"-week-"+week),week,major,order,fixtures);
    }
}
