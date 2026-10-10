package io.github.unofficialret3.cssim.manager.ranking;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import java.util.*;
/** Immutable global ranking and exactly-once BO history. */
public final class RankingTable {
    private final RankingRules rules;
    private final List<RankingEntry> entries;
    private final List<Result> history;
    /** One accepted BO result.
     * @param fixture official series identity
     * @param winner series winner
     * @param loser series loser
     * @param delta winner's gained integer rating
     */
    public record Result(FixtureId fixture,ClubId winner,ClubId loser,int delta) { }
    /** Construction is restricted to validated initial/apply transitions. */
    private RankingTable(RankingRules rules,List<RankingEntry> entries,List<Result> history) { this.rules=rules;this.entries=List.copyOf(entries);this.history=List.copyOf(history); }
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
        return new RankingTable(rules,clubs.stream().sorted().map(c->new RankingEntry(c,rules.initial())).toList(),List.of());
    }
    /** Returns current entries in canonical club order.
     * @return immutable entries
     */
    public List<RankingEntry> entries() { return entries; }
    /** Returns result history in official completion order.
     * @return immutable BO history
     */
    public List<Result> history() { return history; }
    /** Sorts global ranking descending with stable ID tie-break.
     * @return ordered immutable ranking
     */
    public List<RankingEntry> ordered() { return entries.stream().sorted(Comparator.comparingInt(RankingEntry::rating).reversed().thenComparing(RankingEntry::club)).toList(); }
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
        int delta=(int)StrictMath.round(rules.k()*(1.0-expected));int nextA=Math.addExact(a,delta),nextB=Math.subtractExact(b,delta);
        var next=entries.stream().map(e->new RankingEntry(e.club(),e.club().equals(winner)?nextA:e.club().equals(loser)?nextB:e.rating())).toList();
        var results=new ArrayList<>(history);results.add(new Result(fixture,winner,loser,delta));
        return new RankingUpdate(new RankingTable(rules,next,results),a,nextA,b,nextB);
    }
    /** Value equality supports deterministic state comparison.
     * @param other candidate table
     * @return whether content and history are equal
     */
    @Override public boolean equals(Object other) { return other instanceof RankingTable t&&rules.equals(t.rules)&&entries.equals(t.entries)&&history.equals(t.history); }
    /** Hashes immutable table content.
     * @return value hash
     */
    @Override public int hashCode() { return Objects.hash(rules,entries,history); }
}
