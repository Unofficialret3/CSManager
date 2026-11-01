package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.management.ManagementService;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Everything the human club may know about one player: who he is, his skills (exact for own players, scouting estimates for others), how far he can grow, his contract, every series he played with its statistics, and his titles.
 * @param id career identity
 * @param name gamertag
 * @param fullName first name, gamertag and family name
 * @param age age in years
 * @param club employer, empty for a free agent
 * @param clubName employer name or "Free agent"
 * @param own whether he plays for the human club
 * @param caller whether he is his club's designated caller
 * @param exact the ten skills in canonical order when he is an own player, otherwise empty
 * @param estimate the ten skill intervals the human club knows
 * @param overallLow lower edge of his overall rating
 * @param overallHigh upper edge of his overall rating
 * @param potentialLow lower edge of the overall he can grow towards
 * @param potentialHigh upper edge of the overall he can grow towards
 * @param contract wage and remaining time, if he has a contract
 * @param matches every series he played, newest first
 * @param totals sums over those series
 * @param titles the tournaments he won
 */
public record PlayerProfileView(CareerPlayerId id,String name,String fullName,int age,Optional<ClubId> club,String clubName,boolean own,boolean caller,List<Double> exact,List<PlayerEstimate.Interval> estimate,
        double overallLow,double overallHigh,double potentialLow,double potentialHigh,Optional<Contract> contract,List<MatchLine> matches,Totals totals,List<String> titles) {
    /** A running contract.
     * @param weeklyCents wage per week
     * @param weeksLeft weeks until it ends, counting the current one
     */
    public record Contract(long weeklyCents,int weeksLeft) { }
    /** One series.
     * @param fixture fixture identity
     * @param season season number
     * @param week week of the season
     * @param tournament tournament title or identity
     * @param opponent the other club
     * @param won whether his club won
     * @param mapsFor maps won by his club
     * @param mapsAgainst maps won by the opponent
     * @param rounds rounds he played
     * @param kills enemy kills
     * @param deaths deaths
     * @param assists assists
     * @param adr average firearm damage per round
     * @param rating rating of the series, NaN if unknown
     */
    public record MatchLine(String fixture,int season,int week,String tournament,String opponent,boolean won,int mapsFor,int mapsAgainst,int rounds,int kills,int deaths,int assists,double adr,double rating) { }
    /** Sums over all series.
     * @param series series played
     * @param wins series won
     * @param rounds rounds played
     * @param kills enemy kills
     * @param deaths deaths
     * @param assists assists
     * @param averageRating mean of the series ratings, NaN without any
     * @param averageAdr damage per round over all rounds, NaN without rounds
     */
    public record Totals(int series,int wins,int rounds,int kills,int deaths,int assists,double averageRating,double averageAdr) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public PlayerProfileView { exact=List.copyOf(exact);estimate=List.copyOf(estimate);matches=List.copyOf(matches);titles=List.copyOf(titles);Objects.requireNonNull(id);Objects.requireNonNull(contract); }
    /** The overall a player can grow towards as the human club may know it: exact-ish for own players, widened by the scouting margin for others.
     * @param career current career
     * @param player any career of the world
     * @return {low, high} potential overall in skill points
     * @throws IllegalArgumentException if the player is unknown
     */
    public static double[] potential(CareerState career,CareerPlayerId player) {
        var s=career.season();var p=s.world().player(player);boolean own=s.world().ownerOf(player).equals(s.controlledClub())&&s.controlledClub().isPresent();
        double margin=ManagementService.marginOf(career,player);var est=own?PlayerEstimate.of(p,0):PlayerEstimate.noisy(p,margin,s.seed());
        double lo=est.attributes().stream().mapToDouble(PlayerEstimate.Interval::low).average().orElse(0);
        double target=s.development().player(player).targets().stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double pm=own?4:Math.max(4,margin*1.2);double shift=(new Random(s.seed()*7919L+player.value().hashCode()).nextDouble()*2-1)*PlayerEstimate.NOISE_SHARE*pm;
        double pLow=Math.max(lo,Math.max(0,target+shift-pm));return new double[]{pLow,Math.min(100,Math.max(pLow,target+shift+pm))};
    }
    /** Builds the profile.
     * @param career current career
     * @param player any career of the world
     * @return profile
     * @throws IllegalArgumentException if the player is unknown
     */
    public static PlayerProfileView of(CareerState career,CareerPlayerId player) {
        var s=career.season();var p=s.world().player(player);var human=s.controlledClub();var owner=s.world().ownerOf(player);
        boolean own=owner.isPresent()&&owner.equals(human);
        double margin=ManagementService.marginOf(career,player);
        var a=p.attributes();var values=List.of(a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure());
        var est=own?PlayerEstimate.of(p,0):PlayerEstimate.noisy(p,margin,s.seed());
        double lo=est.attributes().stream().mapToDouble(PlayerEstimate.Interval::low).average().orElse(0),hi=est.attributes().stream().mapToDouble(PlayerEstimate.Interval::high).average().orElse(0);
        var pot=potential(career,player);double pLow=pot[0],pHigh=pot[1];
        var contract=s.contracts().active().stream().filter(c->c.player().equals(player)).findFirst().map(c->new Contract(c.weeklyCents(),Math.max(0,c.endWeek()-s.absoluteWeek())));
        var lines=new ArrayList<MatchLine>();var seasons=new ArrayList<SeasonState>(career.archive().stream().map(r->r.state()).toList());seasons.add(s);
        for(var season:seasons)for(var r:season.results()) {
            var mine=r.players().stream().filter(x->x.careerId().equals(player)).findFirst();if(mine.isEmpty())continue;
            var prepared=season.preparedFor(r.fixtureId());if(prepared.isEmpty())continue;var pm2=prepared.get();
            boolean teamA=mine.get().stats().team().value().endsWith("a");var other=teamA?pm2.clubB():pm2.clubA();boolean won=r.winner().equals(teamA?pm2.clubA():pm2.clubB());
            var t=season.tournamentOf(r.fixtureId());var st=mine.get().stats();
            String title=t.map(x->season.rules().largeWorld()?TournamentView.of(season,x.id()).title():x.id().value()).orElse("");
            lines.add(new MatchLine(r.fixtureId().value(),season.seasonIndex(),t.map(x->x.week()).orElse(0),title,season.world().club(other).name(),won,teamA?r.scoreA():r.scoreB(),teamA?r.scoreB():r.scoreA(),st.roundsPlayed(),st.enemyKills(),st.deaths(),st.assists(),
                st.roundsPlayed()==0?Double.NaN:st.enemyFirearmDamage()/st.roundsPlayed(),st.rating().orElse(Double.NaN)));
        }
        Collections.reverse(lines);
        int wins=0,rounds=0,k=0,d=0,as=0;double ratings=0;int rated=0;double dmg=0;
        for(var l:lines) { if(l.won())wins++;rounds+=l.rounds();k+=l.kills();d+=l.deaths();as+=l.assists();if(!Double.isNaN(l.rating())) { ratings+=l.rating();rated++; }if(!Double.isNaN(l.adr()))dmg+=l.adr()*l.rounds(); }
        var totals=new Totals(lines.size(),wins,rounds,k,d,as,rated==0?Double.NaN:ratings/rated,rounds==0?Double.NaN:dmg/rounds);
        var titles=career.trophies().stream().filter(t->t.player().equals(player)).map(t->"Season "+t.seasonIndex()+" — "+t.tournament().value()+(t.points()>1?" (Major)":"")).toList();
        return new PlayerProfileView(player,p.name(),p.fullName(),p.age(),owner,owner.map(c->s.world().club(c).name()).orElse("Free agent"),own,owner.map(c->s.world().club(c).designatedIgl().equals(player)).orElse(false),own?values:List.of(),est.attributes(),lo,hi,pLow,pHigh,contract,lines,totals,titles);
    }
}
