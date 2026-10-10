package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.Objects;
/** One accepted bank loan: a separate repayment obligation, not income.
 * @param id identity, equal to the accepted offer id
 * @param club debtor
 * @param payout cents received
 * @param repayment cents owed at maturity
 * @param takenWeek week of acceptance
 * @param dueWeek week the repayment is booked
 * @param repaid whether the repayment has been booked
 */
public record Loan(String id,ClubId club,long payout,long repayment,int takenWeek,int dueWeek,boolean repaid) {
    /** Validates terms.
     * @throws NullPointerException if a reference is null
     * @throws IllegalArgumentException for blank id, non-positive amounts, repayment below payout or due before taken
     */
    public Loan { Objects.requireNonNull(club);if(id==null||id.isBlank()||payout<=0||repayment<payout||dueWeek<=takenWeek||takenWeek<1)throw new IllegalArgumentException("Invalid loan"); }
    /** Marks the loan repaid.
     * @return repaid copy
     */
    Loan markRepaid() { return new Loan(id,club,payout,repayment,takenWeek,dueWeek,true); }
}
