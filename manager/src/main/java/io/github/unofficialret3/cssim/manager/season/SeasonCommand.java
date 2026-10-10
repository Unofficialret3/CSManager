package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.finance.BudgetAllocation;
import io.github.unofficialret3.cssim.manager.world.ClubId;
/** Explicit revision-checked manager input. */
public sealed interface SeasonCommand permits SeasonCommand.BeginMatch,SeasonCommand.FinishMatch,SeasonCommand.NextWeek,SeasonCommand.Reallocate,SeasonCommand.AcceptLoan,SeasonCommand.DeclineLoan,SeasonCommand.DevGrant {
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
}
