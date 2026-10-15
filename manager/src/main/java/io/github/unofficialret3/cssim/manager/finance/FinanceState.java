package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Immutable money state of the whole world; every list keeps its explicit order.
 * @param ledgers one ledger per club in world order
 * @param salaries wage obligations of the week being opened, a projection of the contracts
 * @param loans all accepted loans in acceptance order
 * @param debt open human debt situation, pausing the world
 * @param gameOver terminal reason if the human club failed its debt decision
 * @param devMode whether marked developer money is allowed
 */
public record FinanceState(List<ClubLedger> ledgers,List<io.github.unofficialret3.cssim.manager.contracts.WageObligation> salaries,List<Loan> loans,Optional<DebtDecision> debt,Optional<String> gameOver,boolean devMode) {
    /** Copies lists and rejects duplicate clubs or a simultaneous debt and game over.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if invariants are violated
     */
    public FinanceState {
        ledgers=List.copyOf(ledgers);salaries=List.copyOf(salaries);loans=List.copyOf(loans);Objects.requireNonNull(debt);Objects.requireNonNull(gameOver);
        if(ledgers.stream().map(ClubLedger::club).distinct().count()!=ledgers.size()||loans.stream().map(Loan::id).distinct().count()!=loans.size()||debt.isPresent()&&gameOver.isPresent())throw new IllegalArgumentException("Inconsistent finance state");
    }
    /** Resolves a club ledger.
     * @param club club identity
     * @return ledger
     * @throws IllegalArgumentException if the club has no ledger
     */
    public ClubLedger ledger(ClubId club) { return ledgers.stream().filter(l->l.club().equals(club)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown club ledger: "+club)); }
    /** Sums the disbursements of a club's unrepaid loans.
     * @param club debtor
     * @return outstanding nominal cents
     */
    public long outstanding(ClubId club) { return loans.stream().filter(l->l.club().equals(club)&&!l.repaid()).mapToLong(Loan::payout).reduce(0,Math::addExact); }
    /** Replaces one ledger preserving world order.
     * @param ledger updated ledger
     * @return new state
     * @throws IllegalArgumentException if the club is unknown
     */
    FinanceState withLedger(ClubLedger ledger) { ledger(ledger.club());return new FinanceState(ledgers.stream().map(l->l.club().equals(ledger.club())?ledger:l).toList(),salaries,loans,debt,gameOver,devMode); }
}
