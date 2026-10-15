package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.transfer.MarketFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class OfferAffordabilityTest {
    @Test void theReserveCountsCommittedWagesAndLoansButNotPaidWeeksOrFutureIncome() throws Exception {
        var c=career(Optional.empty());
        // Week one is open and paid; legacy wages still run in weeks 2-4 (5 x 100,000 each); nothing is committed in week 5.
        assertEquals(3*500_000,OfferService.reserve(c,club(1),5));
        assertEquals(500_000,OfferService.reserve(c,club(1),2));assertEquals(0,OfferService.reserve(c,club(1),1));
        var s=c.season();var f=s.finance();var loans=new ArrayList<>(f.loans());loans.add(new Loan("l",club(1),1_000_000,1_050_000,1,4,false));loans.add(new Loan("far",club(1),1_000_000,1_050_000,1,9,false));
        var withLoan=new CareerState(rebuilt(s,s.world(),s.contracts(),new FinanceState(f.ledgers(),f.salaries(),loans,f.debt(),f.gameOver(),f.devMode())),c.archive(),c.commands(),c.transfers());
        assertEquals(3*500_000+1_050_000,OfferService.reserve(withLoan,club(1),5),"only the loan inside the horizon counts");
    }
    @Test void previewAndAcceptanceUseTheSameFormulaAtTheBoundary() throws Exception {
        var c=career(Optional.empty());long cash=c.season().finance().ledger(club(1)).cash();assertEquals(2_500_000,cash);
        // Offer between series: weeks 1..5 are five wages, plus 3 x 500,000 committed = exactly the cash at 200,000.
        var exact=offer("exact",club(1),fa(1),200_000,8,c);var over=offer("over",club(1),fa(2),200_001,8,c);
        assertTrue(OfferService.preview(c,exact).accepted());assertFalse(OfferService.preview(c,over).accepted());
        assertEquals(2_500_000,OfferService.preview(c,exact).reserveCents()+OfferService.preview(c,exact).commitmentCents());
        assertEquals(Optional.of(club(1)),resolve(submit(c,exact),"r").season().world().ownerOf(fa(1)));
        assertThrows(IllegalArgumentException.class,()->submit(c,over));
        var rejectedAtResolve=resolve(c,"noop");assertEquals(c.season().contracts(),rejectedAtResolve.season().contracts());
    }
    @Test void aShortContractOnlyReservesItsOwnWeeks() throws Exception {
        var c=career(Optional.empty());
        // Four weeks starting now cover weeks 1-4 of the horizon 1-5: 4 x wage, not 5.
        var four=offer("four",club(1),fa(1),250_000,4,c);var preview=OfferService.preview(c,four);
        assertEquals(4*250_000,preview.commitmentCents());assertTrue(preview.accepted());
    }
    @Test void twoOffersOfOneClubShareTheSameCashInPlayerOrder() throws Exception {
        var c=career(Optional.empty());
        var done=resolve(send(send(c,"a",club(1),fa(1),150_000,8),"b",club(1),fa(2),150_000,8),"r");
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(fa(1)));assertEquals(Optional.empty(),done.season().world().ownerOf(fa(2)),"the second signing no longer fits next to the first");
        assertTrue(done.season().finance().ledger(club(1)).cash()>=OfferService.reserve(done,club(1),5),"cash never falls below the shared reserve");
    }
    @Test void otherClubsAreHeldToTheSameRulesAsTheHumanClub() throws Exception {
        var human=career(Optional.of(club(1)));var ai=career(Optional.empty());
        assertEquals(OfferService.preview(human,offer("x",club(1),fa(1),200_001,8,human)).accepted(),OfferService.preview(ai,offer("x",club(1),fa(1),200_001,8,ai)).accepted());
        assertEquals(OfferService.preview(human,offer("y",club(2),fa(1),200_000,8,human)).accepted(),OfferService.preview(ai,offer("y",club(2),fa(1),200_000,8,ai)).accepted());
    }
}
