package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.view.OfficeView;
import org.junit.jupiter.api.Test;
import static io.github.unofficialret3.cssim.manager.contracts.ContractFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class ContractFinanceTest {
    @Test void officePreviewAndBookingUseTheSameContractProjection() throws Exception {
        var done=weekOneDone();var before=done.season();
        var view=OfficeView.of(before,HUMAN);
        // Five legacy wages minus the expiring starter, plus the bench player's contract.
        assertEquals(4*100_000+100_000,view.upcomingTotal());
        long cash=before.finance().ledger(HUMAN).cash();
        var opened=nextWeek(done).season();
        assertEquals(cash-view.upcomingTotal(),opened.finance().ledger(HUMAN).cash(),"preview equals the actual booking");
        assertEquals(ContractService.salaries(opened.contracts(),opened.absoluteWeek()),opened.finance().salaries(),"standing salaries are exactly the contract projection");
    }
    @Test void expiredWagesAreNeverBookedAndOtherClubsStillPayWhileTheHumanRepairsTheRoster() throws Exception {
        var opened=nextWeek(weekOneDone());
        for(var ledger:opened.season().finance().ledgers()) {
            long wages=ledger.entries().stream().filter(e->e.kind()==LedgerEntry.Kind.WAGE&&e.week()==2).mapToLong(LedgerEntry::amount).sum();
            assertEquals(ledger.club().equals(HUMAN)?-500_000:-500_000,wages,ledger.club().value());
        }
        assertTrue(opened.season().finance().ledger(HUMAN).entries().stream().noneMatch(e->e.id().equals("wage-w2-"+EXPIRING.value())));
        assertEquals(CareerPhase.ROSTER_DECISION,opened.phase(),"payments were not suspended by the roster decision");
    }
    @Test void everyFixedAgreementComesFromAContractAndNeverFromTwoSources() throws Exception {
        var s=weekOneDone().season();
        assertEquals(s.finance().salaries().size(),s.finance().salaries().stream().map(a->a.player().value()+a.club().value()).distinct().count());
        assertEquals(ContractService.salaries(s.contracts(),1).size(),40+1,"initial projection of week one is the 40 legacy contracts plus the contracted bench player");
    }
}
