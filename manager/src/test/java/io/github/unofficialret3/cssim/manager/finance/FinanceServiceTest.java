package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class FinanceServiceTest {
    static WorldState world() throws Exception { return WorldGenerator.generate(42,PrototypeRulesJson.bundled()); }
    static FinanceRules rules() { return FinanceRules.prototype(); }
    /** Rule card whose clubs start with the given cash entirely in Operations. */
    static FinanceRules poor(long cash) { var r=rules();return new FinanceRules(cash,r.weeklyWage(),r.regularWinner(),r.regularFinalist(),r.regularSemifinalist(),r.majorWinner(),r.majorFinalist(),r.majorSemifinalist(),0,0,cash,r.loanPayout(),r.loanMaxOutstanding(),r.loanFeeBasisPoints(),r.loanTermWeeks()); }
    @Test void initialStateFollowsRulesAndSalaryAgreementsFollowRosters() throws Exception {
        var w=world();var f=FinanceService.initial(w,rules(),false);
        assertEquals(8,f.ledgers().size());assertEquals(40,f.salaries().size());
        for(var l:f.ledgers()) { assertEquals(3_000_000,l.cash());assertEquals(new BudgetAllocation(1_000_000,1_500_000,500_000),l.allocation()); }
        assertEquals(w.clubs().stream().map(Club::id).toList(),f.ledgers().stream().map(ClubLedger::club).toList());
    }
    @Test void openingAWeekBooksEachWageExactlyOnce() throws Exception {
        var f=FinanceService.initial(world(),rules(),false);
        var opened=FinanceService.openWeek(f,1,Optional.empty(),rules());
        for(var l:opened.ledgers()) { assertEquals(2_500_000,l.cash());assertEquals(5,l.entries().size()); }
        assertEquals(opened,FinanceService.openWeek(opened,1,Optional.empty(),rules()));
        assertTrue(opened.debt().isEmpty());assertTrue(opened.gameOver().isEmpty());
        var two=FinanceService.openWeek(opened,2,Optional.empty(),rules());
        assertEquals(2_000_000,two.ledger(two.ledgers().get(0).club()).cash());
    }
    @Test void emptySalaryPotButEnoughCashIsPaidWithoutInsolvency() throws Exception {
        var f=FinanceService.initial(world(),rules(),false);var club=f.ledgers().get(0).club();
        f=FinanceService.reallocate(f,club,new BudgetAllocation(2_000_000,0,1_000_000));
        var opened=FinanceService.openWeek(f,1,Optional.of(club),rules());
        assertEquals(2_500_000,opened.ledger(club).cash());assertTrue(opened.debt().isEmpty());
        assertEquals(opened.ledger(club).cash(),opened.ledger(club).allocation().total());
    }
    @Test void reallocationOfInsolventOrUnknownClubIsRejected() throws Exception {
        var r=poor(100_000);var f=FinanceService.initial(world(),r,false);var club=f.ledgers().get(0).club();
        var opened=FinanceService.openWeek(f,1,Optional.of(club),r);
        assertEquals(-400_000,opened.ledger(club).cash());
        assertThrows(IllegalArgumentException.class,()->FinanceService.reallocate(opened,club,new BudgetAllocation(0,0,0)));
        assertThrows(IllegalArgumentException.class,()->FinanceService.reallocate(f,new ClubId("nope"),new BudgetAllocation(0,0,100_000)));
    }
    @Test void shortfallProducesExactlyOneDebtSituationForTheHumanClub() throws Exception {
        var r=poor(100_000);var f=FinanceService.initial(world(),r,false);var club=f.ledgers().get(0).club();
        var opened=FinanceService.openWeek(f,1,Optional.of(club),r);
        assertEquals(club,opened.debt().orElseThrow().club());assertEquals(400_000,opened.debt().orElseThrow().shortfall());
        assertEquals(5,opened.ledger(club).entries().size());
    }
    @Test void previewAndBookingShareTheSameObligations() throws Exception {
        var f=FinanceService.initial(world(),rules(),false);var club=f.ledgers().get(0).club();
        var preview=FinanceService.obligations(f,1,club,rules());
        var booked=FinanceService.openWeek(f,1,Optional.empty(),rules()).ledger(club).entries();
        assertEquals(preview,booked);
    }
    @Test void devGrantNeedsDevModeAndIsMarked() throws Exception {
        var f=FinanceService.initial(world(),rules(),false);var club=f.ledgers().get(0).club();
        assertThrows(IllegalArgumentException.class,()->FinanceService.devGrant(f,1,club,100_000,"dev-1"));
        var dev=FinanceService.initial(world(),rules(),true);
        var granted=FinanceService.devGrant(dev,1,club,100_000,"dev-1");
        assertEquals(3_100_000,granted.ledger(club).cash());assertEquals(LedgerEntry.Kind.DEV_GRANT,granted.ledger(club).entries().getLast().kind());
    }
}
