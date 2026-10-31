package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** The season goals the board sets for the human club and how far they are met. Each goal met at the season's end earns a cash bonus from the board; no goal changes contracts or the game's end. Derived from the state.
 * @param club the managed club
 * @param seasonIndex running season
 * @param finished whether the season is over and the statuses are final
 * @param goals the goals in display order
 */
public record BoardGoalsView(ClubId club,int seasonIndex,boolean finished,List<Goal> goals) {
    /** Status of a goal. */
    public enum Status { /** Reached at the season's end. */ MET, /** Currently fine. */ ON_TRACK, /** Currently missed. */ AT_RISK, /** Missed at the season's end. */ FAILED }
    /** One goal.
     * @param key {@code RANK}, {@code WINS} or {@code SOLVENCY}
     * @param text what the board wants
     * @param current where the club stands now
     * @param status current status
     */
    public record Goal(String key,String text,String current,Status status) { }
    /** Copies the list.
     * @throws NullPointerException if input is null
     */
    public BoardGoalsView { goals=List.copyOf(goals);Objects.requireNonNull(club); }
    /** Share of series the board expects to be won. */
    public static final double WIN_SHARE=0.4;
    /** Builds the goals.
     * @param career current career
     * @param club managed club
     * @return the goals of the running season
     * @throws IllegalArgumentException if the club is unknown
     */
    public static BoardGoalsView of(CareerState career,ClubId club) {
        var s=career.season();s.world().club(club);var bonus=io.github.unofficialret3.cssim.manager.management.ManagementService.rules(career).boardBonusCents();boolean done=s.phase()==SeasonPhase.SEASON_FINISHED;var goals=new ArrayList<Goal>();
        int previous;
        if(career.archive().isEmpty()) {
            var start=s.ranking().start();int mine=start.stream().filter(e->e.club().equals(club)).findFirst().orElseThrow().rating();previous=0;boolean seen=false;
            for(var e:start) { if(e.club().equals(club)) { seen=true;continue; } if(e.rating()>mine||e.rating()==mine&&!seen)previous++; }
        }
        else previous=career.archive().getLast().state().ranking().position(club);
        int target=previous==0?0:previous-1;
        int now=s.ranking().position(club);
        goals.add(new Goal("RANK",(previous==0?"Stay ranked first":"Finish ranked "+(target+1)+" or better (last season: "+(previous+1)+")")+" — bonus "+euro(bonus.get(0)),"Rank "+(now+1),result(now<=target||(!done&&s.week()*2<=s.rules().weeks()),done)));
        int played=0,won=0;
        for(var r:s.results()) { var p=s.preparedFor(r.fixtureId());if(p.isEmpty())continue;var m=p.get();if(!m.clubA().equals(club)&&!m.clubB().equals(club))continue;played++;if(r.winner().equals(club))won++; }
        boolean enough=won>=Math.ceil(WIN_SHARE*played);boolean fine=done?played>0&&enough:played<5||enough;
        goals.add(new Goal("WINS","Win at least "+Math.round(WIN_SHARE*100)+" % of your series — bonus "+euro(bonus.get(1)),won+" of "+played,result(fine,done)));
        var office=OfficeView.of(career,club);boolean solvent=office.cash()>0&&office.debt().isEmpty();
        goals.add(new Goal("SOLVENCY","End the season with positive cash and no open debt — bonus "+euro(bonus.get(2)),euro(office.cash())+(office.debt().isPresent()?" (debt open)":""),result(solvent,done)));
        return new BoardGoalsView(club,s.seasonIndex(),done,goals);
    }
    private static String euro(long cents) { return String.format(java.util.Locale.GERMANY,"%,d €",cents/100); }
    private static Status result(boolean ok,boolean done) { return done?(ok?Status.MET:Status.FAILED):(ok?Status.ON_TRACK:Status.AT_RISK); }
}
