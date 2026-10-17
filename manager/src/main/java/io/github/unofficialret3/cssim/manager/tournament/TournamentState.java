package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Immutable tournament: the frozen field in seed order and its series. The legacy eight-team knockout has all seven series from the start;
 * the large-world formats create the Swiss rounds as earlier rounds finish and fill playoff slots from group and phase results ({@link TournamentFormats}).
 * @param id tournament identity
 * @param week first calendar week of the tournament; the Major lasts three weeks
 * @param kind format
 * @param tier host tier (0 = S), or -1 for the Major and for the legacy bracket
 * @param block calendar block of the week, 0 = block A (weekend), 1 = block B
 * @param planningSeed seed from which every series seed is derived; 0 for the legacy bracket, whose series carry their own seeds
 * @param seeding frozen ordered participant snapshot, best seed first
 * @param fixtures all series created so far, in creation order; playoff slots exist from the start and are filled as the stages finish
 * @param declined clubs that were invited and declined, so a replacement is never the same club twice
 */
public record TournamentState(TournamentId id,int week,Kind kind,int tier,int block,long planningSeed,List<ClubId> seeding,List<Fixture> fixtures,List<ClubId> declined) {
    /** Tournament formats. */
    public enum Kind {
        /** Legacy eight-team knockout with seven series. */ KNOCKOUT8(8,7),
        /** Legacy week-four Major of eight teams. */ KNOCKOUT8_MAJOR(8,7),
        /** Twelve teams: two Swiss groups, then playoffs. */ STANDARD(12,23),
        /** Sixteen teams, playoffs only. */ BIG16(16,15),
        /** Twenty-four teams: four Swiss groups, then playoffs. */ BIG24(24,47),
        /** Thirty-two teams in three Swiss phases and playoffs. */ MAJOR(32,0);
        private final int teams;
        private final int maxFixtures;
        Kind(int teams,int maxFixtures) { this.teams=teams;this.maxFixtures=maxFixtures; }
        /** Returns the field size.
         * @return participants
         */
        public int teams() { return teams; }
        /** Tells whether this format is a Major.
         * @return true for both Major variants
         */
        public boolean major() { return this==KNOCKOUT8_MAJOR||this==MAJOR; }
        /** Tells whether the format is the legacy fixed bracket.
         * @return true for the two eight-team variants
         */
        public boolean legacy() { return this==KNOCKOUT8||this==KNOCKOUT8_MAJOR; }
        /** Number of weeks the tournament occupies.
         * @return 3 for the Major, otherwise 1
         */
        public int weeks() { return this==MAJOR?3:1; }
    }
    /** Copies validated bracket state.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException for invalid counts, calendar or identities
     */
    public TournamentState {
        Objects.requireNonNull(id);Objects.requireNonNull(kind);seeding=List.copyOf(seeding);fixtures=List.copyOf(fixtures);declined=List.copyOf(declined);
        boolean badLegacy=kind.legacy()&&(week<1||week>4||kind.major()!=(week==4)||fixtures.size()!=7||tier!=-1||block!=0||planningSeed!=0);
        if(badLegacy||week<1||block<0||block>1||seeding.size()!=kind.teams()||seeding.stream().distinct().count()!=seeding.size()||fixtures.isEmpty()||fixtures.size()>(kind==Kind.MAJOR?200:kind.maxFixtures)
            ||fixtures.stream().map(Fixture::id).distinct().count()!=fixtures.size()||!kind.legacy()&&kind!=Kind.MAJOR&&(tier<0)||kind==Kind.MAJOR&&tier!=-1)throw new IllegalArgumentException("Invalid tournament");
        for(var f:fixtures) { if(f.clubA().isPresent()&&!seeding.contains(f.clubA().get())||f.clubB().isPresent()&&!seeding.contains(f.clubB().get()))throw new IllegalArgumentException("Foreign tournament participant"); }
        if(declined.stream().distinct().count()!=declined.size()||declined.stream().anyMatch(seeding::contains))throw new IllegalArgumentException("Declined clubs must be distinct and outside the field");
    }
    /** Creates a legacy eight-team bracket.
     * @param id tournament identity
     * @param week calendar week in [1,4]
     * @param major whether seeded from the week-three ranking
     * @param seeding frozen ordered participant snapshot
     * @param fixtures four quarterfinals, two semifinals and final
     */
    public TournamentState(TournamentId id,int week,boolean major,List<ClubId> seeding,List<Fixture> fixtures) { this(id,week,major?Kind.KNOCKOUT8_MAJOR:Kind.KNOCKOUT8,-1,0,0,seeding,fixtures,List.of()); }
    /** Tells whether this is a Major.
     * @return true for a Major of either kind
     */
    public boolean major() { return kind.major(); }
    /** Returns the last calendar week of the tournament.
     * @return the week itself, or two weeks later for the three-week Major
     */
    public int endWeek() { return week+kind.weeks()-1; }
    /** Resolves a fixture.
     * @param fixture fixture identity
     * @return scheduled fixture
     * @throws IllegalArgumentException if fixture is unknown
     */
    public Fixture fixture(FixtureId fixture) { return fixtures.stream().filter(f->f.id().equals(fixture)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown fixture")); }
    /** Finds the first ready series in canonical order, regardless of the calendar.
     * @return next series if tournament is unfinished
     */
    public Optional<Fixture> nextFixture() { return fixtures.stream().filter(Fixture::ready).findFirst(); }
    /** Calendar week in which a series is played: Swiss phase one in the first week, phase two in the second, phase three and the playoffs of a Major in the third; everything else in the tournament's week.
     * @param fixture a series of this tournament
     * @return one-based career-season week
     */
    public int weekOf(Fixture fixture) {
        if(kind!=Kind.MAJOR)return week;
        String s=fixture.stage();return s.startsWith("p1:")?week:s.startsWith("p2:")?week+1:week+2;
    }
    /** Finds the first ready series that is due in or before a week.
     * @param currentWeek calendar week of the season
     * @return next series of this tournament that may be played now
     */
    public Optional<Fixture> nextFixture(int currentWeek) { return fixtures.stream().filter(f->f.ready()&&weekOf(f)<=currentWeek).findFirst(); }
    /** Returns the final series.
     * @return the fixture staged {@code final}, or the seventh fixture of a legacy bracket
     */
    public Fixture finalFixture() { return kind.legacy()?fixtures.get(6):fixtures.stream().filter(f->f.stage().equals("final")).findFirst().orElseThrow(); }
    /** Returns tournament champion after the final.
     * @return winner if complete
     */
    public Optional<ClubId> champion() { return finalFixture().winner(); }
    /** Reports tournament completion.
     * @return whether the final has a winner
     */
    public boolean isFinished() { return champion().isPresent(); }
    /** Final standing of one participant. */
    public enum Placement {
        /** Won the final. */ WINNER,
        /** Lost the final. */ FINALIST,
        /** Lost a semifinal. */ SEMIFINALIST,
        /** Lost a quarterfinal. */ QUARTERFINALIST,
        /** Lost the round of sixteen of a sixteen-team playoff. */ ROUND_OF_16,
        /** Lost the first playoff round of a twenty-four-team event. */ PLAYOFF_ROUND,
        /** Did not advance from the group stage. */ GROUP_EXIT,
        /** Eliminated in the third Major phase. */ PHASE3_EXIT,
        /** Eliminated in the second Major phase. */ PHASE2_EXIT,
        /** Eliminated in the first Major phase. */ PHASE1_EXIT
    }
    /** Derives every participant's placement from the completed tournament.
     * @return placements in seeding order
     * @throws IllegalStateException if the tournament is not finished
     */
    public Map<ClubId,Placement> placements() {
        if(!isFinished())throw new IllegalStateException("Tournament not finished");
        if(!kind.legacy())return TournamentFormats.placements(this);
        var result=new LinkedHashMap<ClubId,Placement>();
        for(var club:seeding) {
            int last=-1;for(int i=0;i<fixtures.size();i++)if(fixtures.get(i).clubA().equals(Optional.of(club))||fixtures.get(i).clubB().equals(Optional.of(club)))last=i;
            var winner=fixtures.get(last).winner();
            result.put(club,last==6?(winner.equals(Optional.of(club))?Placement.WINNER:Placement.FINALIST):last>=4?Placement.SEMIFINALIST:Placement.QUARTERFINALIST);
        }
        return result;
    }
    /** Commits a winner and fills exactly the corresponding next slots.
     * @param fixture official series
     * @param winner participating winner
     * @return new bracket, or identical state for the same duplicate result
     * @throws IllegalArgumentException for missing/not-ready series or conflicting/foreign winner
     */
    public TournamentState recordWinner(FixtureId fixture,ClubId winner) {
        var current=fixture(fixture);int i=fixtures.indexOf(current);
        if(current.winner().isPresent()) { if(current.winner().get().equals(winner))return this;throw new IllegalArgumentException("Conflicting winner"); }
        if(!current.ready()||(!current.clubA().get().equals(winner)&&!current.clubB().get().equals(winner)))throw new IllegalArgumentException("Invalid result");
        var next=new ArrayList<>(fixtures);next.set(i,current.with(current.clubA(),current.clubB(),Optional.of(winner)));
        if(!kind.legacy())return TournamentFormats.settle(new TournamentState(id,week,kind,tier,block,planningSeed,seeding,next,declined));
        if(i<6) { int parent=i<4?4+i/2:6;var f=next.get(parent);next.set(parent,f.with(i%2==0?Optional.of(winner):f.clubA(),i%2==1?Optional.of(winner):f.clubB(),f.winner())); }
        return new TournamentState(id,week,kind,tier,block,planningSeed,seeding,next,declined);
    }
    /** Replaces the frozen field of a tournament that has not started, e.g. after a club declined its invitation.
     * @param newSeeding new ordered field of the same size
     * @param newDeclined clubs that declined, none of them in the field
     * @return tournament with a freshly opened bracket for the new field
     * @throws IllegalStateException if a series has already been played
     * @throws IllegalArgumentException if the legacy bracket is used or the field is invalid
     */
    public TournamentState withField(List<ClubId> newSeeding,List<ClubId> newDeclined) {
        if(kind.legacy())throw new IllegalArgumentException("The legacy bracket has a fixed field");
        if(fixtures.stream().anyMatch(f->f.winner().isPresent()))throw new IllegalStateException("The tournament has started");
        return TournamentFormats.open(kind,id,week,tier,block,planningSeed,newSeeding,newDeclined);
    }
}
