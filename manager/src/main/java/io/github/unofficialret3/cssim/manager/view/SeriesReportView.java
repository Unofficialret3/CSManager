package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.match.CompletedSeries;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** One finished series as a match report: result, scoreboard of both teams and, where the full replay was kept (the human club's own series), the map veto and side choices.
 * @param fixture fixture identity
 * @param season season number
 * @param week week of the season
 * @param tournament tournament title
 * @param clubA first club
 * @param clubB second club
 * @param nameA first club name
 * @param nameB second club name
 * @param mapsA maps won by the first club
 * @param mapsB maps won by the second club
 * @param winner winning club
 * @param teamA scoreboard of the first club
 * @param teamB scoreboard of the second club
 * @param veto veto and side steps in order, empty when the replay was not kept
 * @param vetoNote why the veto is missing, empty when it is shown
 */
public record SeriesReportView(String fixture,int season,int week,String tournament,ClubId clubA,ClubId clubB,String nameA,String nameB,int mapsA,int mapsB,ClubId winner,List<Row> teamA,List<Row> teamB,List<String> veto,String vetoNote) {
    /** One player's line.
     * @param player career identity
     * @param name gamertag
     * @param kills enemy kills
     * @param deaths deaths
     * @param assists assists
     * @param adr average firearm damage per round
     * @param clutches clutches won
     * @param clutchTries clutches attempted
     * @param rating series rating, NaN if unknown
     */
    public record Row(CareerPlayerId player,String name,int kills,int deaths,int assists,double adr,int clutches,int clutchTries,double rating) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public SeriesReportView { teamA=List.copyOf(teamA);teamB=List.copyOf(teamB);veto=List.copyOf(veto);Objects.requireNonNull(winner); }
    /** Builds the report.
     * @param career current career
     * @param fixtureId a finished series of this or an earlier season
     * @return report
     * @throws IllegalArgumentException if no such series was played
     */
    public static SeriesReportView of(CareerState career,FixtureId fixtureId) {
        var seasons=new ArrayList<SeasonState>(career.archive().stream().map(r->r.state()).toList());seasons.add(career.season());
        for(var s:seasons)for(var r:s.results()) {
            if(!r.fixtureId().equals(fixtureId))continue;
            var prepared=s.preparedFor(fixtureId).orElseThrow(()->new IllegalArgumentException("The series snapshot is missing"));
            var world=s.world();var a=new ArrayList<Row>();var b=new ArrayList<Row>();
            for(var x:r.players()) {
                var st=x.stats();var row=new Row(x.careerId(),world.player(x.careerId()).name(),st.enemyKills(),st.deaths(),st.assists(),st.roundsPlayed()==0?Double.NaN:st.enemyFirearmDamage()/st.roundsPlayed(),st.clutchWins(),st.clutchAttempts(),st.rating().orElse(Double.NaN));
                (st.team().value().endsWith("a")?a:b).add(row);
            }
            Comparator<Row> byRating=Comparator.comparingDouble((Row x)->Double.isNaN(x.rating())?-1:x.rating()).reversed();a.sort(byRating);b.sort(byRating);
            var t=s.tournamentOf(fixtureId);String title=t.map(x->s.rules().largeWorld()?TournamentView.of(s,x.id()).title():x.id().value()).orElse("");
            var steps=new ArrayList<String>();String note="";
            if(r.isCompact())note="The map veto is recorded only for your own series.";
            else {
                try {
                    var root=(Map<?,?>)JsonParser.parse(r.replayJson());
                    for(var v:(List<?>)root.get("vetoJournal")) { var m=(Map<?,?>)v;boolean first=String.valueOf(m.get("team")).endsWith("a");String origin=String.valueOf(m.get("origin")).toLowerCase(Locale.ROOT).replace('_',' ');
                        steps.add((first?world.club(prepared.clubA()).name():world.club(prepared.clubB()).name())+" "+verb(String.valueOf(m.get("action")))+" "+m.get("map")+"  ("+origin+")"); }
                    for(var v:(List<?>)root.get("sideChoiceJournal")) { var m=(Map<?,?>)v;boolean first=String.valueOf(m.get("team")).endsWith("a");
                        steps.add((first?world.club(prepared.clubA()).name():world.club(prepared.clubB()).name())+" chose "+m.get("side")+" on "+m.get("map")); }
                } catch(RuntimeException unreadable) { note="The recorded veto could not be read."; }
            }
            return new SeriesReportView(fixtureId.value(),s.seasonIndex(),t.map(x->x.week()).orElse(0),title,prepared.clubA(),prepared.clubB(),world.club(prepared.clubA()).name(),world.club(prepared.clubB()).name(),r.scoreA(),r.scoreB(),r.winner(),a,b,steps,note);
        }
        throw new IllegalArgumentException("No such finished series: "+fixtureId.value());
    }
    private static String verb(String action) { return action.contains("BAN")?"banned":action.contains("PICK")?"picked":action.contains("DECIDER")||action.contains("REMAINING")?"plays":action.toLowerCase(Locale.ROOT); }
}
