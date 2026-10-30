package io.github.unofficialret3.cssim.manager.finance;
import java.util.Objects;
/** One immutable cash movement with a stable booking identity.
 * @param id unique booking identity, the idempotency key
 * @param week calendar week of booking
 * @param kind reason for the movement
 * @param amount signed cents; outflows negative, inflows positive
 * @param memo short human-readable explanation
 */
public record LedgerEntry(String id,int week,Kind kind,long amount,String memo) {
    /** Movement categories; DEV_GRANT is a marked cheat inflow, LOAN_PAYOUT is financing rather than profit. */
    public enum Kind {
        /** Weekly player wage (outflow). */ WAGE,
        /** Tournament prize money (inflow). */ PRIZE,
        /** Loan disbursement (inflow). */ LOAN_PAYOUT,
        /** Loan repayment (outflow). */ LOAN_REPAYMENT,
        /** Developer-mode money (inflow). */ DEV_GRANT,
        /** Transfer fee paid by the buying club (outflow). */ TRANSFER_OUT,
        /** Transfer fee received by the selling club (inflow). */ TRANSFER_IN,
        /** Weekly sponsor income (inflow). */ SPONSOR,
        /** Marked cash injection into a rebooted AI club (inflow); it is the only money the world does not earn. */ INJECTION,
        /** Cash the board pays for a met season goal (inflow). */ BOARD_BONUS,
        /** Operations spending of the human club, such as scouting orders and the scouting department (outflow, drawn from the Operations pot first). */ OPERATIONS;
        /** Reports whether this kind reduces cash.
         * @return true for outflow kinds
         */
        boolean outflow() { return this==WAGE||this==LOAN_REPAYMENT||this==TRANSFER_OUT||this==OPERATIONS; }
    }
    /** Validates identity and that the sign matches the kind.
     * @throws NullPointerException if a reference is null
     * @throws IllegalArgumentException for a blank id, bad week, zero amount or wrong sign
     */
    public LedgerEntry {
        Objects.requireNonNull(kind);Objects.requireNonNull(memo);
        if(id==null||id.isBlank()||week<1||amount==0||kind.outflow()!=(amount<0)||amount==Long.MIN_VALUE)throw new IllegalArgumentException("Invalid ledger entry");
    }
}
