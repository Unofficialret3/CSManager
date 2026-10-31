package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Pure money transitions over {@link FinanceState}; calendar sequencing stays in the season coordinator. */
public final class FinanceService {
    /** Stateless boundary. */
    private FinanceService() { }
    /** Creates opening ledgers and wage agreements for every club.
     * @param world validated world
     * @param rules money rules
     * @param devMode whether developer grants are allowed
     * @return opening state without any booking
     * @throws NullPointerException if input is null
     */
    public static FinanceState initial(WorldState world,FinanceRules rules,boolean devMode) {
        var ledgers=new ArrayList<ClubLedger>();var salaries=new ArrayList<io.github.unofficialret3.cssim.manager.contracts.WageObligation>();
        for(var club:world.clubs()) { ledgers.add(ClubLedger.open(club.id(),rules.startCash(),rules.openingAllocation()));for(var player:club.activeRoster())salaries.add(new io.github.unofficialret3.cssim.manager.contracts.WageObligation(player.value(),club.id(),rules.weeklyWage())); }
        return new FinanceState(ledgers,salaries,List.of(),List.of(),Optional.empty(),Optional.empty(),devMode);
    }
    /** Replaces the standing wage list by a contract projection without any booking.
     * @param state current money state
     * @param salaries projection of the contracts effective in the week about to open
     * @return state with identical ledgers, loans and decisions
     * @throws NullPointerException if an argument is null
     */
    public static FinanceState withSalaries(FinanceState state,List<io.github.unofficialret3.cssim.manager.contracts.WageObligation> salaries) {
        return new FinanceState(state.ledgers(),salaries,state.income(),state.loans(),state.debt(),state.gameOver(),state.devMode());
    }
    /** Replaces the weekly income projection by the sponsor contracts of the week about to open, without any booking.
     * @param state current money state
     * @param income projection of the sponsor contracts effective in that week
     * @return state with identical ledgers, loans and decisions
     * @throws NullPointerException if an argument is null
     */
    public static FinanceState withIncome(FinanceState state,List<io.github.unofficialret3.cssim.manager.contracts.IncomeObligation> income) {
        return new FinanceState(state.ledgers(),state.salaries(),income,state.loans(),state.debt(),state.gameOver(),state.devMode());
    }
    /** Reboots a club's money: its unrepaid loans are written off and its cash is brought to a multiple of the opening cash by one marked injection.
     * The pots return to their opening split. A club above the opening cash keeps it and receives nothing.
     * @param state current money state
     * @param club rebooted club
     * @param week absolute week of the booking
     * @param rules money rules
     * @param capitalFactor multiple of the opening cash the club is brought to
     * @return state with the injection booked; each reboot of a club has its own numbered booking
     * @throws IllegalArgumentException if the club is unknown
     */
    public static FinanceState rebootClub(FinanceState state,ClubId club,int week,FinanceRules rules,int capitalFactor) {
        var loans=new ArrayList<Loan>();for(var l:state.loans())loans.add(l.club().equals(club)&&!l.repaid()?l.markRepaid():l);
        var ledger=state.ledger(club);long target=Math.multiplyExact(rules.startCash(),(long)capitalFactor);long amount=target-ledger.cash();
        long earlier=ledger.entries().stream().filter(e->e.kind()==LedgerEntry.Kind.INJECTION).count();
        if(amount>0)ledger=ledger.post(new LedgerEntry("injection-w"+week+"-"+club.value()+"-"+(earlier+1),week,LedgerEntry.Kind.INJECTION,amount,"Cash injection into the rebooted club"));
        if(ledger.cash()==target) { var open=rules.openingAllocation();ledger=ledger.reallocate(new BudgetAllocation(open.transfers()*capitalFactor,open.salaries()*capitalFactor,open.operations()*capitalFactor)); }
        return new FinanceState(state.ledgers(),state.salaries(),state.income(),loans,Optional.empty(),state.gameOver(),state.devMode()).withLedger(ledger);
    }
    /** Books the unpaid wage of the current week for a contract that starts now; repeating it books nothing more.
     * @param state current money state
     * @param club paying club
     * @param week absolute week being paid
     * @param player employed career
     * @param cents positive weekly wage
     * @return state with the wage booked once; a week the club already paid for this player is never charged again
     * @throws IllegalArgumentException if the club is unknown or the wage is not positive
     */
    public static FinanceState bookWage(FinanceState state,ClubId club,int week,CareerPlayerId player,long cents) { return bookWage(state,club,week,player.value(),cents); }
    /** Books the unpaid wage of the current week for any payee that starts now, such as a coach; repeating it books nothing more.
     * @param state current money state
     * @param club paying club
     * @param week absolute week being paid
     * @param payeeId player or staff identity
     * @param cents positive weekly wage
     * @return state with the wage booked once
     * @throws IllegalArgumentException if the club is unknown or the wage is not positive
     */
    public static FinanceState bookWage(FinanceState state,ClubId club,int week,String payeeId,long cents) {
        String id="wage-w"+week+"-"+payeeId;
        if(state.ledger(club).entries().stream().anyMatch(e->e.id().equals(id)))return state;
        return state.withLedger(state.ledger(club).post(new LedgerEntry(id,week,LedgerEntry.Kind.WAGE,-cents,"Weekly wage "+payeeId)));
    }
    /** Books the severance for a player a club releases; the same booking again changes nothing.
     * @param state current money state
     * @param club paying club
     * @param week absolute week of the release
     * @param player released player
     * @param cents positive amount
     * @return state with the severance booked once
     * @throws IllegalArgumentException if the club is unknown or the amount is not positive
     */
    public static FinanceState bookSeverance(FinanceState state,ClubId club,int week,CareerPlayerId player,long cents) {
        if(cents<=0)throw new IllegalArgumentException("Severance is positive");
        String id="severance-w"+week+"-"+player.value();
        if(state.ledger(club).entries().stream().anyMatch(e->e.id().equals(id)))return state;
        return state.withLedger(state.ledger(club).post(new LedgerEntry(id,week,LedgerEntry.Kind.WAGE,-cents,"Severance for "+player.value())));
    }
    /** Books one operations payment of a club, such as a scouting order; the same booking again changes nothing.
     * @param state current money state
     * @param club paying club
     * @param week absolute week of the booking
     * @param id unique booking identity
     * @param cents positive amount
     * @param memo short explanation
     * @return state with the payment booked once
     * @throws IllegalArgumentException if the club is unknown or the amount is not positive
     */
    public static FinanceState bookOperations(FinanceState state,ClubId club,int week,String id,long cents,String memo) {
        if(cents<=0)throw new IllegalArgumentException("Operations payments are positive");
        return state.withLedger(state.ledger(club).post(new LedgerEntry(id,week,LedgerEntry.Kind.OPERATIONS,-cents,memo)));
    }
    /** Moves a transfer fee from the buyer to the seller; the world's total cash is unchanged.
     * A zero fee books nothing. The fee leaves the buyer's Transfers pot first.
     * @param state current money state
     * @param buyer paying club
     * @param seller receiving club
     * @param fee non-negative fee in cents
     * @param offerId offer identity used in both booking ids
     * @param week absolute week of the booking
     * @return state with both entries booked exactly once
     * @throws IllegalArgumentException if a club is unknown or the fee is negative
     */
    public static FinanceState bookTransfer(FinanceState state,ClubId buyer,ClubId seller,long fee,String offerId,int week) {
        if(fee<0)throw new IllegalArgumentException("Negative fee");if(fee==0)return state;
        var out=state.withLedger(state.ledger(buyer).post(new LedgerEntry("transfer-out-"+offerId,week,LedgerEntry.Kind.TRANSFER_OUT,-fee,"Transfer fee "+offerId)));
        return out.withLedger(out.ledger(seller).post(new LedgerEntry("transfer-in-"+offerId,week,LedgerEntry.Kind.TRANSFER_IN,fee,"Transfer fee "+offerId)));
    }
    /** Lists everything a club owes when the given week opens: due repayments, then wages.
     * Booking and the Office preview both use this single source.
     * @param state current money state
     * @param week week to open
     * @param club paying club
     * @param rules money rules
     * @return entries in booking order
     */
    public static List<LedgerEntry> obligations(FinanceState state,int week,ClubId club,FinanceRules rules) {
        var list=new ArrayList<LedgerEntry>();
        for(var loan:state.loans())if(loan.club().equals(club)&&!loan.repaid()&&loan.dueWeek()==week)list.add(new LedgerEntry("repay-"+loan.id(),week,LedgerEntry.Kind.LOAN_REPAYMENT,-loan.repayment(),"Loan repayment "+loan.id()));
        for(var income:state.income())if(income.club().equals(club))list.add(new LedgerEntry("sponsor-w"+week+"-"+income.sourceId(),week,LedgerEntry.Kind.SPONSOR,income.weeklyCents(),"Sponsor "+income.sourceId()));
        for(var agreement:state.salaries())if(agreement.club().equals(club))list.add(new LedgerEntry("wage-w"+week+"-"+agreement.payeeId(),week,LedgerEntry.Kind.WAGE,-agreement.weeklyCents(),"Weekly wage "+agreement.payeeId()));
        return list;
    }
    /** Books all obligations of a week once, auto-resolves AI debt and pauses on human debt.
     * Repeating the call for the same week changes nothing.
     * @param state current money state
     * @param week week being opened
     * @param human human club, if any
     * @param rules money rules
     * @return state with wages booked and, if the human club is below zero, an open debt or game over
     * @throws IllegalStateException if an AI club cannot be financed; no money is invented
     */
    public static FinanceState openWeek(FinanceState state,int week,Optional<ClubId> human,FinanceRules rules) {
        if(state.debt().isPresent()||state.gameOver().isPresent())return state;
        var current=state;
        for(var club:state.ledgers().stream().map(ClubLedger::club).toList()) {
            var due=obligations(current,week,club,rules);var ledger=current.ledger(club);
            for(var entry:due)ledger=ledger.post(entry);
            var loans=new ArrayList<Loan>();for(var loan:current.loans())loans.add(loan.club().equals(club)&&!loan.repaid()&&loan.dueWeek()==week?loan.markRepaid():loan);
            current=new FinanceState(current.ledgers(),current.salaries(),current.income(),loans,current.debt(),current.gameOver(),current.devMode()).withLedger(ledger);
        }
        for(var club:current.ledgers().stream().map(ClubLedger::club).toList()) {
            if(human.filter(club::equals).isPresent()||current.ledger(club).cash()>=0)continue;
            var offer=offerFor(current,week,club,rules).orElseThrow(()->new IllegalStateException("AI club cannot be financed: "+club.value()));
            current=book(current,club,offer,week);
        }
        if(human.isPresent()&&current.ledger(human.get()).cash()<0) {
            var club=human.get();long shortfall=-current.ledger(club).cash();var offer=offerFor(current,week,club,rules);
            current=offer.isPresent()?new FinanceState(current.ledgers(),current.salaries(),current.income(),current.loans(),Optional.of(new DebtDecision(club,shortfall,offer)),Optional.empty(),current.devMode())
                :new FinanceState(current.ledgers(),current.salaries(),current.income(),current.loans(),Optional.empty(),Optional.of("No eligible loan offer for "+club.value()+" with shortfall "+shortfall+" cents"),current.devMode());
        }
        return current;
    }
    /** Computes the single admissible bank offer for an indebted club.
     * @param state current money state
     * @param week week of the offer
     * @param club indebted club
     * @param rules money rules
     * @return offer if the cap holds and the disbursement brings cash to at least zero
     */
    public static Optional<DebtDecision.Offer> offerFor(FinanceState state,int week,ClubId club,FinanceRules rules) {
        long outstanding=state.outstanding(club);
        if(Math.addExact(outstanding,rules.loanPayout())>rules.loanMaxOutstanding()||Math.addExact(state.ledger(club).cash(),rules.loanPayout())<0)return Optional.empty();
        long n=state.loans().stream().filter(l->l.club().equals(club)).count()+1;
        return Optional.of(new DebtDecision.Offer("loan-w"+week+"-"+club.value()+"-"+n,rules.loanPayout(),rules.loanRepayment(),week+rules.loanTermWeeks()));
    }
    /** Books an accepted offer: payout entry plus a separate repayment obligation. */
    private static FinanceState book(FinanceState state,ClubId club,DebtDecision.Offer offer,int week) {
        var ledger=state.ledger(club).post(new LedgerEntry("loan-payout-"+offer.id(),week,LedgerEntry.Kind.LOAN_PAYOUT,offer.payout(),"Loan "+offer.id()));
        var loans=new ArrayList<>(state.loans());loans.add(new Loan(offer.id(),club,offer.payout(),offer.repayment(),week,offer.dueWeek(),false));
        return new FinanceState(state.ledgers(),state.salaries(),state.income(),loans,Optional.empty(),state.gameOver(),state.devMode()).withLedger(ledger);
    }
    /** Accepts the pending offer exactly once.
     * @param state current money state
     * @param club indebted club
     * @param offerId offer identity shown to the player
     * @param week current week
     * @return state with disbursement, separate repayment duty and the pause lifted
     * @throws IllegalArgumentException if no matching debt decision is open
     */
    public static FinanceState acceptLoan(FinanceState state,ClubId club,String offerId,int week) {
        var offer=pending(state,club,offerId);return book(state,club,offer,week);
    }
    /** Declines the pending offer, which ends the human club's career.
     * @param state current money state
     * @param club indebted club
     * @param offerId offer identity
     * @return terminal state with a reason
     * @throws IllegalArgumentException if no matching debt decision is open
     */
    public static FinanceState declineLoan(FinanceState state,ClubId club,String offerId) {
        pending(state,club,offerId);
        return new FinanceState(state.ledgers(),state.salaries(),state.income(),state.loans(),Optional.empty(),Optional.of("Loan declined by "+club.value()+" with shortfall "+state.debt().orElseThrow().shortfall()+" cents"),state.devMode());
    }
    /** Requires the exact open decision. */
    private static DebtDecision.Offer pending(FinanceState state,ClubId club,String offerId) {
        var debt=state.debt().orElseThrow(()->new IllegalArgumentException("No open debt decision"));
        var offer=debt.offer().orElseThrow(()->new IllegalArgumentException("No loan offer"));
        if(!debt.club().equals(club)||!offer.id().equals(offerId))throw new IllegalArgumentException("Offer does not match the open decision");return offer;
    }
    /** Moves planning money between pots without any cash movement.
     * @param state current money state
     * @param club club to change
     * @param requested non-negative split summing exactly to its cash
     * @return new state
     * @throws IllegalArgumentException if the club is unknown, in debt or the sum is wrong
     */
    public static FinanceState reallocate(FinanceState state,ClubId club,BudgetAllocation requested) { return state.withLedger(state.ledger(club).reallocate(requested)); }
    /** Books prize money for a finished tournament once; repeating it changes nothing.
     * @param state current money state
     * @param tournament finished bracket
     * @param rules money rules
     * @return state with prizes credited to club cash
     * @throws IllegalStateException if the tournament is unfinished
     */
    public static FinanceState settleTournament(FinanceState state,TournamentState tournament,FinanceRules rules) { return settleTournament(state,tournament,rules,tournament.week()); }
    /** Books prize money for a finished tournament at an absolute career week.
     * @param state current money state
     * @param tournament finished bracket
     * @param rules money rules
     * @param absoluteWeek career week stamped on the booking
     * @return state with prizes credited to club cash
     * @throws IllegalStateException if the tournament is unfinished
     */
    public static FinanceState settleTournament(FinanceState state,TournamentState tournament,FinanceRules rules,int absoluteWeek) {
        var current=state;
        for(var entry:tournament.placements().entrySet()) {
            long prize=prize(tournament.major(),entry.getValue(),rules);if(prize==0)continue;
            var club=entry.getKey();
            current=current.withLedger(current.ledger(club).post(new LedgerEntry("prize-"+tournament.id().value()+"-"+club.value(),absoluteWeek,LedgerEntry.Kind.PRIZE,prize,"Prize "+tournament.id().value()+" "+entry.getValue())));
        }
        return current;
    }
    /** Books the prize money of a finished large-world tournament once; repeating it changes nothing.
     * @param state current money state
     * @param tournamentId identity used in the booking ids
     * @param payouts prize per club, zero amounts are skipped
     * @param absoluteWeek career week stamped on the booking
     * @return state with the prizes credited to club cash
     */
    public static FinanceState settlePayouts(FinanceState state,String tournamentId,java.util.Map<ClubId,Long> payouts,int absoluteWeek) {
        var current=state;
        for(var e:payouts.entrySet()) {
            if(e.getValue()==0)continue;
            current=current.withLedger(current.ledger(e.getKey()).post(new LedgerEntry("prize-"+tournamentId+"-"+e.getKey().value(),absoluteWeek,LedgerEntry.Kind.PRIZE,e.getValue(),"Prize "+tournamentId)));
        }
        return current;
    }
    /** Prize for a placement; eliminated quarterfinalists receive nothing.
     * @param major whether the Major table applies
     * @param placement final standing
     * @param rules money rules
     * @return cents
     */
    public static long prize(boolean major,TournamentState.Placement placement,FinanceRules rules) {
        return switch(placement) { case WINNER->major?rules.majorWinner():rules.regularWinner();case FINALIST->major?rules.majorFinalist():rules.regularFinalist();case SEMIFINALIST->major?rules.majorSemifinalist():rules.regularSemifinalist();default->0; };
    }
    /** Books marked developer money; refused outside developer mode.
     * @param state current money state
     * @param week current week
     * @param club receiving club
     * @param cents positive amount
     * @param id unique booking id
     * @return new state
     * @throws IllegalArgumentException if developer mode is off or the amount is not positive
     */
    public static FinanceState devGrant(FinanceState state,int week,ClubId club,long cents,String id) {
        if(!state.devMode())throw new IllegalArgumentException("Developer mode is off");
        return state.withLedger(state.ledger(club).post(new LedgerEntry(id,week,LedgerEntry.Kind.DEV_GRANT,cents,"Developer grant")));
    }
    /** Pays the board's bonus for one met goal.
     * @param state finance state
     * @param club paid club
     * @param week absolute week of payment
     * @param id unique entry identity
     * @param cents positive amount
     * @param memo readable reason
     * @return state with the inflow booked
     * @throws IllegalArgumentException if the amount is not positive
     */
    public static FinanceState bookBoardBonus(FinanceState state,ClubId club,int week,String id,long cents,String memo) {
        if(cents<=0)throw new IllegalArgumentException("A bonus is positive");
        return state.withLedger(state.ledger(club).post(new LedgerEntry(id,week,LedgerEntry.Kind.BOARD_BONUS,cents,memo)));
    }
}
