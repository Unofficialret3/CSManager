package io.github.unofficialret3.cssim.manager.finance;
/** Planning split of one club's cash into three non-negative pots; not a separate balance.
 * @param transfers cents planned for transfers
 * @param salaries cents planned for salaries
 * @param operations cents planned for operations
 */
public record BudgetAllocation(long transfers,long salaries,long operations) {
    /** Rejects negative pots.
     * @throws IllegalArgumentException if any pot is negative
     */
    public BudgetAllocation { if(transfers<0||salaries<0||operations<0)throw new IllegalArgumentException("Negative budget pot"); }
    /** Sums the pots with overflow checking.
     * @return total planned cents
     * @throws ArithmeticException on overflow
     */
    public long total() { return Math.addExact(Math.addExact(transfers,salaries),operations); }
}
