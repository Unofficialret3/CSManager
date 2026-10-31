package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.management.ManagementService;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** What the human club knows about one other club: standing, recent form, head-to-head and the roster as scouting estimates. Derived from the state only.
 * @param club the viewing club
 * @param opponent the reported club
 * @param name opponent name
 * @param rank opponent ranking position, 1 is best
 * @param points opponent ranking points
 * @param tier opponent tier name, empty outside the large world
 * @param form the opponent's latest series of this season, newest first
 * @param wins series the viewing club won against the opponent, all seasons
 * @param losses series the viewing club lost against the opponent, all seasons
 * @param caller the opponent's designated caller
 * @param roster estimates of the opponent's registered players
 */
public record OpponentReportView(ClubId club,ClubId opponent,String name,int rank,int points,Optional<String> tier,List<Played> form,int wins,int losses,String caller,List<PlayerEstimate> roster) {
    /** One finished series.
     * @param fixture fixture identity
     * @param against the other club
     * @param won whether the reported club won
     * @param own series score of the reported club
     * @param other series score of the other club
     */
    public record Played(String fixture,ClubId against,boolean won,int own,int other) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public OpponentReportView { form=List.copyOf(form);roster=List.copyOf(roster);Objects.requireNonNull(tier);Objects.requireNonNull(name); }
    /** Finds the club the human club plays next.
     * @param career current career
     * @return opponent of the next due series, empty if none is due or no club is controlled
     */
    public static Optional<ClubId> next(CareerState career) {
        var s=career.season();if(s.controlledClub().isEmpty())return Optional.empty();var me=s.controlledClub().get();
        return s.dueFixtures().stream().filter(f->f.ready()&&(f.clubA().equals(Optional.of(me))||f.clubB().equals(Optional.of(me)))).findFirst().map(f->f.clubA().equals(Optional.of(me))?f.clubB().orElseThrow():f.clubA().orElseThrow());
    }
    /** Builds the report.
     * @param career current career
     * @param club viewing club
     * @param opponent reported club
     * @return report
     * @throws IllegalArgumentException if a club is unknown or both are the same
     */
    public static OpponentReportView of(CareerState career,ClubId club,ClubId opponent) {
        var s=career.season();var c=s.world().club(opponent);s.world().club(club);
        if(club.equals(opponent))throw new IllegalArgumentException("A club needs no report on itself");
        var form=new ArrayList<Played>();var seasons=new ArrayList<SeasonState>(career.archive().stream().map(r->r.state()).toList());seasons.add(s);
        int w=0,l=0;
        for(var season:seasons)for(var r:season.results()) {
            var p=season.preparedFor(r.fixtureId());if(p.isEmpty())continue;var m=p.get();
            boolean aIsOpp=m.clubA().equals(opponent),bIsOpp=m.clubB().equals(opponent);if(!aIsOpp&&!bIsOpp)continue;
            var other=aIsOpp?m.clubB():m.clubA();boolean won=r.winner().equals(opponent);
            if(other.equals(club)) { if(won)l++;else w++; }
            if(season==s)form.add(0,new Played(r.fixtureId().value(),other,won,aIsOpp?r.scoreA():r.scoreB(),aIsOpp?r.scoreB():r.scoreA()));
        }
        var tier=s.rules().largeWorld()?Optional.of(Tiers.name(Tiers.tierOf(s.ranking(),s.rules().world().orElseThrow(),opponent))):Optional.<String>empty();
        var roster=c.registeredRoster().stream().map(id->PlayerEstimate.noisy(s.world().player(id),ManagementService.marginOf(career,id),s.seed())).toList();
        return new OpponentReportView(club,opponent,c.name(),s.ranking().position(opponent)+1,s.ranking().rating(opponent),tier,form.stream().limit(5).toList(),w,l,s.world().player(c.designatedIgl()).name(),roster);
    }
}
