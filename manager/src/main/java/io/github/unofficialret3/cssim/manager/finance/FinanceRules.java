package io.github.unofficialret3.cssim.manager.finance;
/** Versioned prototype money rules in cents. All values are unvalidated balance proposals.
 * @param startCash opening cash per club
 * @param weeklyWage wage per player and week
 * @param regularWinner regular tournament winner prize
 * @param regularFinalist regular tournament finalist prize
 * @param regularSemifinalist prize per regular semifinal loser
 * @param majorWinner Major winner prize
 * @param majorFinalist Major finalist prize
 * @param majorSemifinalist prize per Major semifinal loser
 * @param allocTransfers opening Transfers pot
 * @param allocSalaries opening Salaries pot
 * @param allocOperations opening Operations pot
 * @param loanPayout disbursement of one bank offer
 * @param loanMaxOutstanding cap on the summed unrepaid disbursements of one club
 * @param loanFeeBasisPoints one-time surcharge in basis points of the disbursement
 * @param loanTermWeeks weeks from acceptance to repayment
 */
public record FinanceRules(long startCash,long weeklyWage,long regularWinner,long regularFinalist,long regularSemifinalist,long majorWinner,long majorFinalist,long majorSemifinalist,long allocTransfers,long allocSalaries,long allocOperations,long loanPayout,long loanMaxOutstanding,int loanFeeBasisPoints,int loanTermWeeks) {
    /** Validates ranges and that the opening pots sum to the opening cash.
     * @throws IllegalArgumentException for negative amounts, a pot/cash mismatch or invalid loan terms
     */
    public FinanceRules {
        if(startCash<0||weeklyWage<0||regularWinner<0||regularFinalist<0||regularSemifinalist<0||majorWinner<0||majorFinalist<0||majorSemifinalist<0||loanPayout<=0||loanMaxOutstanding<loanPayout||loanFeeBasisPoints<0||loanTermWeeks<1)throw new IllegalArgumentException("Invalid finance rules");
        if(new BudgetAllocation(allocTransfers,allocSalaries,allocOperations).total()!=startCash)throw new IllegalArgumentException("Opening pots must equal opening cash");
    }
    /** The proposed prototype card: 30,000.00 start, 1,000.00 wages, 10,000 bank offer.
     * @return proposed rules
     */
    public static FinanceRules prototype() { return new FinanceRules(3_000_000,100_000,800_000,400_000,200_000,1_600_000,800_000,400_000,1_000_000,1_500_000,500_000,1_000_000,2_000_000,500,4); }
    /** Opening pot plan.
     * @return opening allocation
     */
    public BudgetAllocation openingAllocation() { return new BudgetAllocation(allocTransfers,allocSalaries,allocOperations); }
    /** Repayment amount of one disbursement including the one-time surcharge.
     * @return cents owed
     * @throws ArithmeticException on overflow
     */
    public long loanRepayment() { return Math.addExact(loanPayout,Math.multiplyExact(loanPayout,(long)loanFeeBasisPoints)/10_000); }
}
