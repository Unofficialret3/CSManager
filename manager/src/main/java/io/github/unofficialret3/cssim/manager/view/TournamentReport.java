package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Post-tournament report of one club; states observations only, never causal claims such as training effects.
 * @param tournament reported tournament
 * @param club viewed club
 * @param placement final standing
 * @param matches the club's series in bracket order
 * @param ratingBefore club rating before its first series of the tournament
 * @param ratingAfter club rating after its last series of the tournament
 * @param prize prize money booked for the club, in cents
 * @param wagesPaid wages booked in the tournament's week, in cents
 * @param cash cash after settlement, in cents
 * @param openLoans unrepaid loans of the club
 * @param players observed per-player totals over the club's series
 */
public record TournamentReport(TournamentId tournament,ClubId club,TournamentState.Placement placement,List<Match> matches,int ratingBefore,int ratingAfter,long prize,long wagesPaid,long cash,List<Loan> openLoans,List<PlayerLine> players) {
    /** One played series from the club's perspective.
     * @param fixture official fixture
     * @param opponent opposing club
     * @param mapsFor maps won by the viewed club
     * @param mapsAgainst maps won by the opponent
     */
    public record Match(FixtureId fixture,ClubId opponent,int mapsFor,int mapsAgainst) {
        /** Reports the series outcome.
         * @return whether the viewed club won
         */
        public boolean won() { return mapsFor>mapsAgainst; }
    }
    /** Observed totals of one player over the reported series.
     * @param player career identity
     * @param series series played
     * @param rounds rounds played
     * @param kills enemy kills
     * @param deaths deaths
     * @param assists assists
     */
    public record PlayerLine(CareerPlayerId player,int series,int rounds,int kills,int deaths,int assists) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public TournamentReport { matches=List.copyOf(matches);openLoans=List.copyOf(openLoans);players=List.copyOf(players);Objects.requireNonNull(tournament);Objects.requireNonNull(club);Objects.requireNonNull(placement); }
    /** Builds the report of a finished tournament.
     * @param state official season
     * @param tournament tournament identity
     * @param club viewed club
     * @return report
     * @throws IllegalArgumentException if the tournament is unknown or the club did not take part
     * @throws IllegalStateException if the tournament is not finished
     */
    public static TournamentReport from(SeasonState state,TournamentId tournament,ClubId club) {
        var t=state.tournaments().stream().filter(x->x.id().equals(tournament)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown tournament"));
        var placement=t.placements().get(club);if(placement==null)throw new IllegalArgumentException("Club did not take part");
        var ids=t.fixtures().stream().map(Fixture::id).toList();var matches=new ArrayList<Match>();var lines=new LinkedHashMap<CareerPlayerId,int[]>();
        for(var id:state.world().club(club).activeRoster())lines.put(id,new int[5]);
        for(var f:t.fixtures()) {
            if(!f.clubA().equals(Optional.of(club))&&!f.clubB().equals(Optional.of(club)))continue;
            var result=state.results().stream().filter(r->r.fixtureId().equals(f.id())).findFirst().orElseThrow();
            var prepared=state.preparedFor(f.id()).orElseThrow();boolean isA=prepared.clubA().equals(club);
            matches.add(new Match(f.id(),isA?prepared.clubB():prepared.clubA(),isA?result.scoreA():result.scoreB(),isA?result.scoreB():result.scoreA()));
            for(var p:result.players()) { var line=lines.get(p.careerId());if(line==null)continue;line[0]++;line[1]+=p.stats().roundsPlayed();line[2]+=p.stats().enemyKills();line[3]+=p.stats().deaths();line[4]+=p.stats().assists(); }
        }
        int rating=state.ranking().start().stream().filter(e->e.club().equals(club)).findFirst().map(io.github.unofficialret3.cssim.manager.ranking.RankingEntry::rating).orElse(state.rules().initialRating());Integer before=null;int after=rating;
        for(var r:state.ranking().history()) {
            boolean mine=ids.contains(r.fixture())&&(r.winner().equals(club)||r.loser().equals(club));
            if(mine&&before==null)before=rating;
            if(r.winner().equals(club))rating+=r.delta();else if(r.loser().equals(club))rating-=r.loss();
            if(mine)after=rating;
        }
        var ledger=state.finance().ledger(club);long prize=0,wages=0;
        for(var e:ledger.entries()) { if(e.kind()==LedgerEntry.Kind.PRIZE&&e.id().startsWith("prize-"+tournament.value()+"-"))prize+=e.amount();if(e.kind()==LedgerEntry.Kind.WAGE&&e.week()==t.week())wages-=e.amount(); }
        var players=lines.entrySet().stream().map(e->new PlayerLine(e.getKey(),e.getValue()[0],e.getValue()[1],e.getValue()[2],e.getValue()[3],e.getValue()[4])).toList();
        return new TournamentReport(tournament,club,placement,matches,before==null?after:before,after,prize,wages,ledger.cash(),state.finance().loans().stream().filter(l->l.club().equals(club)&&!l.repaid()).toList(),players);
    }
}
