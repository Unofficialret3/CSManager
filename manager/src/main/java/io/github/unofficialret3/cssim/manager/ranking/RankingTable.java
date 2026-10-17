package io.github.unofficialret3.cssim.manager.ranking;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import java.util.*;
/** Immutable global ranking and exactly-once BO history. */
public final class RankingTable {
    private final RankingRules rules;
    private final List<RankingEntry> entries;
    private final List<Result> history;
    private final List<RankingEntry> start;
    private final List<ClubId> order;
    /** One accepted BO result.
     * @param fixture official series identity
     * @param winner series winner
     * @param loser series loser
     * @param delta winner's gained integer rating
     * @param loss loser's lost integer rating; equals the gain except at the cap and the floor
     */
    public record Result(FixtureId fixture,ClubId winner,ClubId loser,int delta,int loss) {
        /** Creates a zero-sum result as in the uncapped ranking.
         * @param fixture official series identity
         * @param winner series winner
         * @param loser series loser
         * @param delta rating moved from loser to winner
         */
        public Result(FixtureId fixture,ClubId winner,ClubId loser,int delta) { this(fixture,winner,loser,delta,delta); }
    }
    /** Construction is restricted to validated initial/apply transitions; {@code order} lists the clubs from first to last and only matters for stable tables. */
    private RankingTable(RankingRules rules,List<RankingEntry> start,List<RankingEntry> entries,List<Result> history,List<ClubId> order) { this.rules=rules;this.start=List.copyOf(start);this.entries=List.copyOf(entries);this.history=List.copyOf(history);this.order=List.copyOf(order); }
    /** Creates initial rankings in canonical identity order.
     * @param clubs participating clubs
     * @param rules parameters
     * @return initial table
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException if clubs are empty or duplicated
     */
    public static RankingTable initial(List<ClubId> clubs,RankingRules rules) {
        Objects.requireNonNull(rules);clubs=List.copyOf(clubs);
        if(clubs.isEmpty()||clubs.stream().distinct().count()!=clubs.size())throw new IllegalArgumentException("Invalid ranking clubs");
        var entries=clubs.stream().sorted().map(c->new RankingEntry(c,rules.initial())).toList();
        return new RankingTable(rules,entries,entries,List.of(),clubs.stream().sorted().toList());
    }
    /** Creates the initial table of a capped ranking: the strongest club starts at the cap and the weakest at {@code bottom}, evenly spaced in between.
     * @param bestToWorst all clubs, strongest first; this order is also the initial order
     * @param rules capped, stable rules
     * @param bottom starting value of the last club
     * @return initial table
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException if the rules have no cap, the clubs are empty or duplicated, or bottom is not below the cap
     */
    public static RankingTable spread(List<ClubId> bestToWorst,RankingRules rules,int bottom) {
        Objects.requireNonNull(rules);var clubs=List.copyOf(bestToWorst);
        if(rules.cap()==0||clubs.size()<2||clubs.stream().distinct().count()!=clubs.size()||bottom<0||bottom>=rules.cap())throw new IllegalArgumentException("Invalid spread start");
        var values=new LinkedHashMap<ClubId,Integer>();
        for(int i=0;i<clubs.size();i++)values.put(clubs.get(i),rules.cap()-(int)StrictMath.round((double)(rules.cap()-bottom)*i/(clubs.size()-1)));
        return fromStart(rules,values,clubs);
    }
    /** Rebuilds the initial table from stored starting values, e.g. before replaying a stored history.
     * @param rules ranking rules
     * @param startValues starting rating per club
     * @param order initial order, first to last
     * @return table without history
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException if the order and the values do not name the same clubs
     */
    public static RankingTable fromStart(RankingRules rules,Map<ClubId,Integer> startValues,List<ClubId> order) {
        Objects.requireNonNull(rules);
        if(startValues.size()!=order.size()||!startValues.keySet().containsAll(order)||order.stream().distinct().count()!=order.size())throw new IllegalArgumentException("Order and starting values differ");
        var entries=order.stream().sorted().map(c->new RankingEntry(c,startValues.get(c))).toList();
        return new RankingTable(rules,entries,entries,List.of(),order);
    }
    /** Tells whether equal ratings keep their earlier order.
     * @return true for capped tables of the large world
     */
    public boolean stable() { return rules.stable(); }
    /** Returns the starting values this table was created with, in canonical club order.
     * @return immutable entries
     */
    public List<RankingEntry> start() { return start; }
    /** Returns current entries in canonical club order.
     * @return immutable entries
     */
    public List<RankingEntry> entries() { return entries; }
    /** Returns result history in official completion order.
     * @return immutable BO history
     */
    public List<Result> history() { return history; }
    /** Sorts global ranking descending; legacy tables break ties by club ID, stable tables keep the previous order of equal clubs.
     * @return ordered immutable ranking
     */
    public List<RankingEntry> ordered() {
        if(rules.stable())return order.stream().map(c->entries.stream().filter(e->e.club().equals(c)).findFirst().orElseThrow()).toList();
        return entries.stream().sorted(Comparator.comparingInt(RankingEntry::rating).reversed().thenComparing(RankingEntry::club)).toList();
    }
    /** Finds the position of a club in the current order.
     * @param club ranked club
     * @return zero-based position, 0 = best
     * @throws IllegalArgumentException if the club is unknown
     */
    public int position(ClubId club) {
        if(rules.stable()) { int i=order.indexOf(club);if(i<0)throw new IllegalArgumentException("Unknown ranked club");return i; }
        var o=ordered();for(int i=0;i<o.size();i++)if(o.get(i).club().equals(club))return i;
        throw new IllegalArgumentException("Unknown ranked club");
    }
    /** Resolves current club value.
     * @param club identity
     * @return rating
     * @throws IllegalArgumentException if club is unknown
     */
    public int rating(ClubId club) { return entries.stream().filter(e->e.club().equals(club)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown ranked club")).rating(); }
    /** Applies exactly one completed BO, with zero-sum integer rounding.
     * @param fixture series identity
     * @param winner winner identity
     * @param loser loser identity
     * @return before/after values and resulting table
     * @throws NullPointerException if fixture is null
     * @throws IllegalArgumentException for selfplay, unknown clubs or conflicting duplicate
     * @throws ArithmeticException if an updated rating overflows int
     */
    public RankingUpdate apply(FixtureId fixture,ClubId winner,ClubId loser) {
        Objects.requireNonNull(fixture);int a=rating(winner),b=rating(loser);
        if(winner.equals(loser))throw new IllegalArgumentException("Self play");
        for(var previous:history)if(previous.fixture().equals(fixture)) {
            if(!previous.winner().equals(winner)||!previous.loser().equals(loser))throw new IllegalArgumentException("Conflicting BO result");
            return new RankingUpdate(this,a,a,b,b);
        }
        double expected=1.0/(1.0+StrictMath.pow(10.0,((double)b-a)/rules.scale()));
        int delta=(int)StrictMath.round(rules.k()*(1.0-expected));
        int gain=delta,loss=delta;
        if(rules.cap()>0) { delta=Math.max(1,delta);gain=Math.min(delta,Math.max(0,rules.cap()-a));loss=Math.min(Math.max(gain,1),b); }
        int nextA=Math.addExact(a,gain),nextB=Math.subtractExact(b,loss);
        var next=entries.stream().map(e->new RankingEntry(e.club(),e.club().equals(winner)?nextA:e.club().equals(loser)?nextB:e.rating())).toList();
        var results=new ArrayList<>(history);results.add(new Result(fixture,winner,loser,gain,loss));
        var nextOrder=order;
        if(rules.stable()) {
            var byRating=new LinkedHashMap<ClubId,Integer>();for(var e:next)byRating.put(e.club(),e.rating());
            var sorted=new ArrayList<>(order);sorted.sort(Comparator.comparingInt((ClubId c)->-byRating.get(c)));nextOrder=sorted;
        }
        return new RankingUpdate(new RankingTable(rules,start,next,results,nextOrder),a,nextA,b,nextB);
    }
    /** Value equality supports deterministic state comparison.
     * @param other candidate table
     * @return whether content and history are equal
     */
    @Override public boolean equals(Object other) { return other instanceof RankingTable t&&rules.equals(t.rules)&&start.equals(t.start)&&entries.equals(t.entries)&&history.equals(t.history)&&order.equals(t.order); }
    /** Hashes immutable table content.
     * @return value hash
     */
    @Override public int hashCode() { return Objects.hash(rules,start,entries,history,order); }
}
