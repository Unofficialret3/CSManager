package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Immutable eight-team knockout state; bracket slots never change after seeding.
 * @param id tournament identity
 * @param week calendar week in [1,4]
 * @param major whether seeded from week-three official ranking
 * @param seeding frozen ordered participant snapshot
 * @param fixtures four quarterfinals, two semifinals and final
 */
public record TournamentState(TournamentId id,int week,boolean major,List<ClubId> seeding,List<Fixture> fixtures) {
    /** Copies validated bracket state.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException for invalid counts, calendar or identities
     */
    public TournamentState { Objects.requireNonNull(id);seeding=List.copyOf(seeding);fixtures=List.copyOf(fixtures);
        if(week<1||week>4||major!=(week==4)||seeding.size()!=8||seeding.stream().distinct().count()!=8||fixtures.size()!=7||fixtures.stream().map(Fixture::id).distinct().count()!=7)throw new IllegalArgumentException("Invalid tournament");
        for(var f:fixtures) { if(f.clubA().isPresent()&&!seeding.contains(f.clubA().get())||f.clubB().isPresent()&&!seeding.contains(f.clubB().get()))throw new IllegalArgumentException("Foreign tournament participant"); }
    }
    /** Resolves a fixture.
     * @param fixture fixture identity
     * @return scheduled fixture
     * @throws IllegalArgumentException if fixture is unknown
     */
    public Fixture fixture(FixtureId fixture) { return fixtures.stream().filter(f->f.id().equals(fixture)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown fixture")); }
    /** Finds the first ready series in canonical bracket order.
     * @return next series if tournament is unfinished
     */
    public Optional<Fixture> nextFixture() { return fixtures.stream().filter(Fixture::ready).findFirst(); }
    /** Returns tournament champion after the final.
     * @return winner if complete
     */
    public Optional<ClubId> champion() { return fixtures.get(6).winner(); }
    /** Reports tournament completion.
     * @return whether the final has a winner
     */
    public boolean isFinished() { return champion().isPresent(); }
    /** Final standing of one participant, derived solely from the knockout path. */
    public enum Placement {
        /** Won the final. */ WINNER,
        /** Lost the final. */ FINALIST,
        /** Lost a semifinal. */ SEMIFINALIST,
        /** Lost a quarterfinal. */ QUARTERFINALIST
    }
    /** Derives every participant's placement from the completed bracket.
     * @return placements in seeding order
     * @throws IllegalStateException if the tournament is not finished
     */
    public Map<ClubId,Placement> placements() {
        if(!isFinished())throw new IllegalStateException("Tournament not finished");
        var result=new LinkedHashMap<ClubId,Placement>();
        for(var club:seeding) {
            int last=-1;for(int i=0;i<fixtures.size();i++)if(fixtures.get(i).clubA().equals(Optional.of(club))||fixtures.get(i).clubB().equals(Optional.of(club)))last=i;
            var winner=fixtures.get(last).winner();
            result.put(club,last==6?(winner.equals(Optional.of(club))?Placement.WINNER:Placement.FINALIST):last>=4?Placement.SEMIFINALIST:Placement.QUARTERFINALIST);
        }
        return result;
    }
    /** Commits a winner and fills exactly the corresponding next-round slot.
     * @param fixture official series
     * @param winner participating winner
     * @return new bracket, or identical state for the same duplicate result
     * @throws IllegalArgumentException for missing/not-ready series or conflicting/foreign winner
     */
    public TournamentState recordWinner(FixtureId fixture,ClubId winner) {
        var current=fixture(fixture);int i=fixtures.indexOf(current);
        if(current.winner().isPresent()) { if(current.winner().get().equals(winner))return this;throw new IllegalArgumentException("Conflicting winner"); }
        if(!current.ready()||(!current.clubA().get().equals(winner)&&!current.clubB().get().equals(winner)))throw new IllegalArgumentException("Invalid result");
        var next=new ArrayList<>(fixtures);next.set(i,new Fixture(current.id(),current.seed(),current.clubA(),current.clubB(),Optional.of(winner)));
        if(i<6) { int parent=i<4?4+i/2:6;var f=next.get(parent);next.set(parent,new Fixture(f.id(),f.seed(),i%2==0?Optional.of(winner):f.clubA(),i%2==1?Optional.of(winner):f.clubB(),f.winner())); }
        return new TournamentState(id,week,major,seeding,next);
    }
}
