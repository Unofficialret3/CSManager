package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Season-end (or season-to-date) balance sheet of all clubs; open debt stays visible.
 * @param phase lifecycle phase when the summary was taken
 * @param champions finished tournaments with their winners in calendar order
 * @param clubs one line per club in ranking order
 * @param gameOver terminal reason if the human club failed
 */
public record SeasonSummary(SeasonPhase phase,Map<TournamentId,ClubId> champions,List<ClubLine> clubs,Optional<String> gameOver) {
    /** One club's standing and money.
     * @param club club identity
     * @param rating official rating
     * @param cash cash in cents
     * @param openDebt summed repayments of unrepaid loans, even if due after the season
     */
    public record ClubLine(ClubId club,int rating,long cash,long openDebt) { }
    /** Copies collections.
     * @throws NullPointerException if input is null
     */
    public SeasonSummary { champions=Collections.unmodifiableMap(new LinkedHashMap<>(champions));clubs=List.copyOf(clubs);Objects.requireNonNull(phase);Objects.requireNonNull(gameOver); }
    /** Summarizes the current season.
     * @param state official season
     * @return summary
     */
    public static SeasonSummary of(SeasonState state) {
        var champions=new LinkedHashMap<TournamentId,ClubId>();for(var t:state.tournaments())t.champion().ifPresent(c->champions.put(t.id(),c));
        var lines=state.ranking().ordered().stream().map(e->new ClubLine(e.club(),e.rating(),state.finance().ledger(e.club()).cash(),state.finance().loans().stream().filter(l->l.club().equals(e.club())&&!l.repaid()).mapToLong(Loan::repayment).sum())).toList();
        return new SeasonSummary(state.phase(),champions,lines,state.finance().gameOver());
    }
}
