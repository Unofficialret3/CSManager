package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** A tournament as a picture: the Swiss group the human club plays in (or the latest group stage) and the knockout rounds with every series created so far.
 * @param id tournament identity
 * @param title readable title
 * @param groupName name of the shown group stage, empty if the tournament has none
 * @param group standing lines of that group, best first
 * @param rounds knockout rounds in playing order; later rounds appear when they are drawn
 * @param champion champion name, empty while undecided
 */
public record BracketView(TournamentId id,String title,String groupName,List<Line> group,List<Round> rounds,Optional<String> champion) {
    /** One club in the group table.
     * @param club club name
     * @param you whether it is the human club
     * @param wins series won
     * @param losses series lost
     */
    public record Line(String club,boolean you,int wins,int losses) { }
    /** One knockout round.
     * @param name round name such as Quarterfinals
     * @param slots its series in bracket order
     */
    public record Round(String name,List<Slot> slots) {
        /** Copies the list.
         * @throws NullPointerException if input is null
         */
        public Round { slots=List.copyOf(slots); }
    }
    /** One knockout series.
     * @param fixture series identity
     * @param a first club name or "tbd"
     * @param b second club name or "tbd"
     * @param aYou whether the first club is the human club
     * @param bYou whether the second club is the human club
     * @param winner winner name, empty while undecided
     * @param score maps won as "2 : 1", empty while undecided or when the score is unknown
     * @param bestOf series length
     */
    public record Slot(FixtureId fixture,String a,String b,boolean aYou,boolean bYou,Optional<String> winner,String score,int bestOf) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public BracketView { group=List.copyOf(group);rounds=List.copyOf(rounds);Objects.requireNonNull(champion); }
    private static final List<String> ORDER=List.of("po","r16","qf","sf","final");
    private static String roundName(String stage) { return switch(stage) { case "po" -> "Play-in";case "r16" -> "Round of 16";case "qf" -> "Quarterfinals";case "sf" -> "Semifinals";case "final" -> "Final";default -> stage; }; }
    /** Projects one tournament.
     * @param state season holding the tournament
     * @param tournament tournament identity
     * @param me the human club, or null
     * @return the picture
     * @throws IllegalArgumentException if the tournament is unknown
     */
    public static BracketView of(SeasonState state,TournamentId tournament,ClubId me) {
        var t=state.tournaments().stream().filter(x->x.id().equals(tournament)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown tournament"));
        var scores=new HashMap<FixtureId,String>();for(var r:state.results())scores.put(r.fixtureId(),r.scoreA()+" : "+r.scoreB());
        // group stage: the group of the human club if it plays in one, else the latest stage prefix
        String prefix="";
        for(var f:t.fixtures())if(f.stage().matches("[gp][A-D1-3]:.*")) {
            String p=f.stage().substring(0,3);
            if(me!=null&&(f.clubA().equals(Optional.of(me))||f.clubB().equals(Optional.of(me)))) { prefix=p; }
            else if(prefix.isEmpty()||me==null)prefix=p;
        }
        var lines=new ArrayList<Line>();
        if(!prefix.isEmpty())for(var s:TournamentFormats.standings(t,prefix))lines.add(new Line(state.world().club(s.club()).name(),s.club().equals(me),s.wins(),s.losses()));
        var rounds=new ArrayList<Round>();
        for(var stage:ORDER) {
            var slots=new ArrayList<Slot>();
            for(var f:t.fixtures())if(f.stage().equals(stage)) {
                String a=f.clubA().map(c->state.world().club(c).name()).orElse("tbd"),b=f.clubB().map(c->state.world().club(c).name()).orElse("tbd");
                slots.add(new Slot(f.id(),a,b,f.clubA().equals(Optional.ofNullable(me)),f.clubB().equals(Optional.ofNullable(me)),f.winner().map(c->state.world().club(c).name()),f.winner().isPresent()?scores.getOrDefault(f.id(),""):"",f.bestOf()));
            }
            if(!slots.isEmpty())rounds.add(new Round(roundName(stage),slots));
        }
        String title=TournamentView.of(state,tournament).title();
        return new BracketView(t.id(),title,prefix.isEmpty()?"":prefix.startsWith("p")?"Swiss phase "+prefix.substring(1,2):"Group "+prefix.substring(1,2).toUpperCase(Locale.ROOT),lines,rounds,t.champion().map(c->state.world().club(c).name()));
    }
    /** Finds the unfinished tournament of this week that the club plays in.
     * @param state season
     * @param club the human club
     * @return its identity, empty if the club is not in a running tournament
     */
    public static Optional<TournamentId> runningOf(SeasonState state,ClubId club) {
        return state.tournaments().stream().filter(t->!t.isFinished()&&t.week()<=state.week()&&state.week()<=t.endWeek()&&t.seeding().contains(club)&&!t.declined().contains(club)).map(t->t.id()).findFirst();
    }
}
