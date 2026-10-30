package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Immutable cent ledger of one club: one cash balance, a pot plan and booked entries.
 * Invariant: the pot plan always sums to {@code max(cash,0)}.
 * @param club owning club
 * @param cash current balance in cents, possibly negative
 * @param allocation planning split of non-negative cash
 * @param entries booked movements in booking order
 */
public record ClubLedger(ClubId club,long cash,BudgetAllocation allocation,List<LedgerEntry> entries) {
    /** Copies entries and enforces the pot-sum invariant.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the plan does not equal max(cash,0) or entry ids repeat
     */
    public ClubLedger {
        Objects.requireNonNull(club);Objects.requireNonNull(allocation);entries=List.copyOf(entries);
        if(allocation.total()!=Math.max(cash,0)||entries.stream().map(LedgerEntry::id).distinct().count()!=entries.size())throw new IllegalArgumentException("Inconsistent ledger");
    }
    /** Opens a ledger without history.
     * @param club owner
     * @param cash opening cash in cents, non-negative
     * @param allocation opening split that sums to cash
     * @return new ledger
     * @throws IllegalArgumentException if cash is negative or the split disagrees
     */
    public static ClubLedger open(ClubId club,long cash,BudgetAllocation allocation) { if(cash<0)throw new IllegalArgumentException("Negative opening cash");return new ClubLedger(club,cash,allocation,List.of()); }
    /** Books an entry exactly once; the same entry again is a no-op.
     * Operations spending drains the Operations pot first when it suffices, and transfer fees the Transfers pot; other outflows drain the Salaries pot first, then the other pots proportionally with remainder
     * cents taken Transfers, Salaries, Operations. Inflows go to Operations. Negative cash zeroes the plan.
     * @param entry movement to book
     * @return new ledger, or this ledger for an identical already-booked entry
     * @throws IllegalArgumentException if the id exists with different content
     * @throws ArithmeticException on cent overflow
     */
    public ClubLedger post(LedgerEntry entry) {
        Objects.requireNonNull(entry);
        for(var old:entries)if(old.id().equals(entry.id())) { if(old.equals(entry))return this;throw new IllegalArgumentException("Conflicting ledger entry id: "+entry.id()); }
        long next=Math.addExact(cash,entry.amount());var list=new ArrayList<>(entries);list.add(entry);BudgetAllocation plan;
        if(entry.amount()>0)plan=cash>=0?new BudgetAllocation(allocation.transfers(),allocation.salaries(),Math.addExact(allocation.operations(),entry.amount())):new BudgetAllocation(0,0,Math.max(next,0));
        else plan=next<0?new BudgetAllocation(0,0,0):entry.kind()==LedgerEntry.Kind.TRANSFER_OUT&&allocation.transfers()>=-entry.amount()?new BudgetAllocation(allocation.transfers()+entry.amount(),allocation.salaries(),allocation.operations()):entry.kind()==LedgerEntry.Kind.OPERATIONS&&allocation.operations()>=-entry.amount()?new BudgetAllocation(allocation.transfers(),allocation.salaries(),allocation.operations()+entry.amount()):drain(-entry.amount());
        return new ClubLedger(club,next,plan,list);
    }
    /** Removes a payment from the pots; the caller guarantees it does not exceed the plan total. */
    private BudgetAllocation drain(long pay) {
        long s=Math.min(pay,allocation.salaries());long rest=pay-s;long t=allocation.transfers(),o=allocation.operations();long other=Math.addExact(t,o);
        long dt=0,dop=0;
        if(rest>0) { dt=Math.multiplyExact(rest,t)/other;dop=Math.multiplyExact(rest,o)/other; }
        long left=rest-dt-dop;long[] pots={t-dt,allocation.salaries()-s,o-dop};
        for(int i=0;i<3&&left>0;i++) { long take=Math.min(left,pots[i]);pots[i]-=take;left-=take; }
        return new BudgetAllocation(pots[0],pots[1],pots[2]);
    }
    /** Replaces the plan without any cash movement.
     * @param requested non-negative split summing exactly to the cash
     * @return new ledger with identical cash and entries
     * @throws IllegalArgumentException if cash is negative or the split disagrees
     */
    public ClubLedger reallocate(BudgetAllocation requested) {
        Objects.requireNonNull(requested);if(cash<0||requested.total()!=cash)throw new IllegalArgumentException("Allocation must sum to non-negative cash");
        return new ClubLedger(club,cash,requested,entries);
    }
}
