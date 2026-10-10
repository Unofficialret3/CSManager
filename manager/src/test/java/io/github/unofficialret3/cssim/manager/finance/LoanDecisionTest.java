package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.season.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LoanDecisionTest {
    /** Month rules where every club starts with the given cash and pays the given weekly wage per player. */
    static PrototypeRules rules(long cash,long wage) throws Exception {
        var b=PrototypeRulesJson.bundled();var f=b.finance();
        var money=new FinanceRules(cash,wage,f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),0,0,cash,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks());
        return new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),money);
    }
    static SeasonState indebted() throws Exception {
        var rules=rules(100_000,100_000);var probe=SeasonState.initial(7,rules,Optional.empty());
        return SeasonState.initial(7,rules,Optional.of(probe.world().clubs().get(0).id()));
    }
    @Test void shortfallPausesTheWorldWithOneConcreteOffer() throws Exception {
        var s=indebted();var club=s.controlledClub().orElseThrow();
        assertEquals(SeasonPhase.DEBT_DECISION,s.phase());assertEquals(-400_000,s.finance().ledger(club).cash());
        var offer=s.finance().debt().orElseThrow().offer().orElseThrow();
        assertEquals(1_000_000,offer.payout());assertEquals(1_050_000,offer.repayment());assertEquals(5,offer.dueWeek());
        assertTrue(s.nextFixture().isEmpty());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.NextWeek("skip",s.revision())));
        for(var other:s.finance().ledgers())if(!other.club().equals(club))assertTrue(other.cash()>=0,"AI clubs auto-resolve their debt");
        assertEquals(7,s.finance().loans().size());
    }
    @Test void acceptingBooksOneFinancingInflowAndSeparateRepaymentDuty() throws Exception {
        var s=indebted();var club=s.controlledClub().orElseThrow();var offer=s.finance().debt().orElseThrow().offer().orElseThrow();
        var cmd=new SeasonCommand.AcceptLoan("accept",s.revision(),offer.id());var after=SeasonCoordinator.apply(s,cmd);
        assertEquals(600_000,after.finance().ledger(club).cash());assertEquals(SeasonPhase.MATCH_PENDING,after.phase());
        var loan=after.finance().loans().stream().filter(l->l.club().equals(club)).findFirst().orElseThrow();
        assertEquals(1_050_000,loan.repayment());assertEquals(5,loan.dueWeek());assertFalse(loan.repaid());
        assertEquals(1,after.finance().ledger(club).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.LOAN_PAYOUT).count());
        assertSame(after,SeasonCoordinator.apply(after,cmd),"duplicate command is a no-op");
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(after,new SeasonCommand.AcceptLoan("accept-2",after.revision(),offer.id())));
    }
    @Test void decliningOrAnUnknownOfferNeverAcceptsAndDecliningIsTerminal() throws Exception {
        var s=indebted();var offer=s.finance().debt().orElseThrow().offer().orElseThrow();
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.AcceptLoan("bad",s.revision(),"other-offer")));
        var over=SeasonCoordinator.apply(s,new SeasonCommand.DeclineLoan("decline",s.revision(),offer.id()));
        assertEquals(SeasonPhase.GAME_OVER,over.phase());assertTrue(over.finance().gameOver().orElseThrow().contains("declined"));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(over,new SeasonCommand.NextWeek("n",over.revision())));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(over,new SeasonCommand.AcceptLoan("late",over.revision(),offer.id())));
    }
    @Test void aShortfallBeyondTheOfferIsGameOverWithReason() throws Exception {
        var r=rules(3_000_000,300_000).finance();var probe=SeasonState.initial(7,rules(3_000_000,300_000),Optional.empty());
        var club=probe.world().clubs().get(0).id();
        var f=FinanceService.initial(probe.world(),r,false);f=f.withLedger(ClubLedger.open(club,0,new BudgetAllocation(0,0,0)));
        var opened=FinanceService.openWeek(f,1,Optional.of(club),r);
        assertTrue(opened.debt().isEmpty());assertTrue(opened.gameOver().orElseThrow().contains("No eligible loan offer"));
        assertEquals(-1_500_000,opened.ledger(club).cash());
    }
    @Test void unfinanceableAiClubStopsTheWorldInsteadOfInventingMoney() throws Exception {
        var rules=rules(0,300_000);
        assertThrows(IllegalStateException.class,()->SeasonState.initial(7,rules,Optional.empty()));
    }
    @Test void repaymentIsBookedOnceAtMaturityAndMayStartANewDebtChain() throws Exception {
        var r=rules(100_000,100_000).finance();var s=indebted();var club=s.controlledClub().orElseThrow();
        var offer=s.finance().debt().orElseThrow().offer().orElseThrow();
        var taken=FinanceService.acceptLoan(s.finance(),club,offer.id(),1);
        var due=FinanceService.openWeek(taken,5,Optional.of(club),r);
        assertTrue(due.loans().stream().filter(l->l.club().equals(club)).allMatch(Loan::repaid));
        assertEquals(600_000-1_050_000-500_000,due.ledger(club).cash());
        assertEquals(950_000,due.debt().orElseThrow().shortfall());
        assertEquals(1,due.ledger(club).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.LOAN_REPAYMENT).count());
        assertEquals(due,FinanceService.openWeek(due,5,Optional.of(club),r),"reopening the same week changes nothing");
    }
    @Test void outstandingCapStopsAThirdOffer() throws Exception {
        var r=rules(100_000,100_000).finance();var s=indebted();var club=s.controlledClub().orElseThrow();
        var f=s.finance();
        var o1=f.debt().orElseThrow().offer().orElseThrow();f=FinanceService.acceptLoan(f,club,o1.id(),1);
        var second=FinanceService.offerFor(f,2,club,r);assertTrue(second.isPresent());
        f=FinanceService.acceptLoan(new FinanceState(f.ledgers(),f.salaries(),f.loans(),Optional.of(new DebtDecision(club,1,second)),Optional.empty(),false),club,second.orElseThrow().id(),2);
        assertEquals(2_000_000,f.outstanding(club));
        assertTrue(FinanceService.offerFor(f,3,club,r).isEmpty());
    }
}
