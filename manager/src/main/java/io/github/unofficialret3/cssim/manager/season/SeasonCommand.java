package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.finance.BudgetAllocation;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.training.TrainingPlan;
import io.github.unofficialret3.cssim.manager.training.WeeklyTrainingOrder;
import java.util.List;
/** Explicit revision-checked manager input. */
public sealed interface SeasonCommand permits SeasonCommand.BeginMatch,SeasonCommand.FinishMatch,SeasonCommand.NextWeek,SeasonCommand.Reallocate,SeasonCommand.AcceptLoan,SeasonCommand.DeclineLoan,SeasonCommand.DevGrant,SeasonCommand.SetTraining,SeasonCommand.SetTrainingOrder,SeasonCommand.SetLineup,SeasonCommand.DeclineInvitation {
    /** Stable input identity for duplicate detection.
     * @return command identity
     */
    String id();
    /** Expected world revision before applying this command.
     * @return nonnegative revision
     */
    long revision();
    /** Freezes the next series.
     * @param id command identity
     * @param revision expected world revision
     * @param match prepared snapshot
     */
    record BeginMatch(String id,long revision,PreparedMatch match) implements SeasonCommand { }
    /** Accepts exactly one official result.
     * @param id command identity
     * @param revision expected world revision
     * @param result terminal engine outcome
     */
    record FinishMatch(String id,long revision,CompletedSeries result) implements SeasonCommand { }
    /** Acknowledges a completed weekly tournament.
     * @param id command identity
     * @param revision expected world revision
     */
    record NextWeek(String id,long revision) implements SeasonCommand { }
    /** Moves planning money between the pots of the human club.
     * @param id command identity
     * @param revision expected world revision
     * @param club club to change
     * @param allocation requested split, summing exactly to its cash
     */
    record Reallocate(String id,long revision,ClubId club,BudgetAllocation allocation) implements SeasonCommand { }
    /** Accepts the open bank offer.
     * @param id command identity
     * @param revision expected world revision
     * @param offerId offer shown to the player
     */
    record AcceptLoan(String id,long revision,String offerId) implements SeasonCommand { }
    /** Declines the open bank offer, ending the career.
     * @param id command identity
     * @param revision expected world revision
     * @param offerId offer shown to the player
     */
    record DeclineLoan(String id,long revision,String offerId) implements SeasonCommand { }
    /** Books marked developer money; rejected outside developer mode.
     * @param id command identity
     * @param revision expected world revision
     * @param club receiving club
     * @param cents positive amount
     */
    record DevGrant(String id,long revision,ClubId club,long cents) implements SeasonCommand { }
    /** Fixes the human club's legacy plan before the first series begins.
     * The original allocation is retained; at freezing, targets default to Aim, neutral aggression
     * and the first loaded map. Ineffective tactics slots become unused slots in the effective order.
     * @param id command identity
     * @param revision expected world revision
     * @param plan weekly plan
     */
    record SetTraining(String id,long revision,TrainingPlan plan) implements SeasonCommand { }
    /** Selects concrete human training targets before the first match of the week.
     * @param id command identity
     * @param revision expected world revision
     * @param order complete current-week order for the controlled club
     */
    record SetTrainingOrder(String id,long revision,WeeklyTrainingOrder order) implements SeasonCommand { }
    /** Sets the human club's slot order and caller before the next series snapshot.
     * @param id command identity
     * @param revision expected world revision
     * @param club club to change
     * @param order the same five players in the desired slot order
     * @param igl caller, one of the five
     */
    record SetLineup(String id,long revision,ClubId club,List<CareerPlayerId> order,CareerPlayerId igl) implements SeasonCommand { }
    /** The human club declines an invitation to a tournament that starts next week; the next club of its tier takes the place.
     * @param id command identity
     * @param revision expected world revision
     * @param club the human club
     * @param tournament the tournament it declines
     */
    record DeclineInvitation(String id,long revision,ClubId club,io.github.unofficialret3.cssim.manager.tournament.TournamentId tournament) implements SeasonCommand { }
}
