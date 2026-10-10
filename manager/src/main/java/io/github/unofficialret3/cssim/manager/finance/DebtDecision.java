package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Open debt situation of the human club: the world is paused until it is resolved.
 * @param club indebted club
 * @param shortfall cents below zero
 * @param offer eligible bank offer, if any
 */
public record DebtDecision(ClubId club,long shortfall,Optional<Offer> offer) {
    /** One concrete bank offer, bound to the week and club it was made for.
     * @param id offer identity
     * @param payout cents disbursed on acceptance
     * @param repayment cents owed at maturity
     * @param dueWeek week the repayment is due
     */
    public record Offer(String id,long payout,long repayment,int dueWeek) { }
    /** Validates the situation.
     * @throws NullPointerException if a reference is null
     * @throws IllegalArgumentException if the shortfall is not positive
     */
    public DebtDecision { Objects.requireNonNull(club);Objects.requireNonNull(offer);if(shortfall<=0)throw new IllegalArgumentException("No shortfall"); }
}
