package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ClubLedgerTest {
    private static final ClubId CLUB=new ClubId("club-01");
    private static ClubLedger start() { return ClubLedger.open(CLUB,3_000_000,new BudgetAllocation(1_000_000,1_500_000,500_000)); }
    private static LedgerEntry wage(String id,long cents) { return new LedgerEntry(id,1,LedgerEntry.Kind.WAGE,-cents,"wage"); }
    @Test void fiveWagesLeaveExactCashAndDuplicateIdsDoNotPayTwice() {
        var ledger=start();
        for(int i=1;i<=5;i++)ledger=ledger.post(wage("w-"+i,100_000));
        assertEquals(2_500_000,ledger.cash());
        assertSame(ledger,ledger.post(wage("w-3",100_000)));
        assertThrows(IllegalArgumentException.class,()->start().post(wage("w-1",100_000)).post(wage("w-1",200_000)));
    }
    @Test void reallocationConservesCashAndAddsNoEntry() {
        var ledger=start();var moved=ledger.reallocate(new BudgetAllocation(0,2_000_000,1_000_000));
        assertEquals(ledger.cash(),moved.cash());assertTrue(moved.entries().isEmpty());
        assertThrows(IllegalArgumentException.class,()->ledger.reallocate(new BudgetAllocation(0,2_000_000,1_000_001)));
        assertThrows(IllegalArgumentException.class,()->new BudgetAllocation(-1,1,1));
    }
    @Test void paymentDrainsSalaryPotThenOtherPotsProportionallyWithCentsInFixedOrder() {
        var ledger=start().post(wage("big",1_600_000));
        assertEquals(1_400_000,ledger.cash());
        assertEquals(new BudgetAllocation(933_333,0,466_667),ledger.allocation());
        assertEquals(ledger.cash(),ledger.allocation().total());
    }
    @Test void emptySalaryPotWithSufficientCashStillPaysInFull() {
        var ledger=start().reallocate(new BudgetAllocation(2_000_000,0,1_000_000)).post(wage("w",100_000));
        assertEquals(2_900_000,ledger.cash());
        assertEquals(new BudgetAllocation(1_933_333,0,966_667),ledger.allocation());
    }
    @Test void negativeCashZeroesAllocationAndCreditsRebuildOperations() {
        var ledger=ClubLedger.open(CLUB,100_000,new BudgetAllocation(0,0,100_000)).post(wage("w",500_000));
        assertEquals(-400_000,ledger.cash());assertEquals(new BudgetAllocation(0,0,0),ledger.allocation());
        var repaid=ledger.post(new LedgerEntry("loan",1,LedgerEntry.Kind.LOAN_PAYOUT,1_000_000,"loan"));
        assertEquals(600_000,repaid.cash());assertEquals(new BudgetAllocation(0,0,600_000),repaid.allocation());
        var income=start().post(new LedgerEntry("prize",1,LedgerEntry.Kind.PRIZE,800_000,"prize"));
        assertEquals(3_800_000,income.cash());assertEquals(1_300_000,income.allocation().operations());
    }
    @Test void rejectsWrongSignsAndOverflow() {
        assertThrows(IllegalArgumentException.class,()->new LedgerEntry("x",1,LedgerEntry.Kind.WAGE,10,"bad"));
        assertThrows(IllegalArgumentException.class,()->new LedgerEntry("x",1,LedgerEntry.Kind.PRIZE,-10,"bad"));
        assertThrows(IllegalArgumentException.class,()->new LedgerEntry("x",1,LedgerEntry.Kind.PRIZE,0,"bad"));
        var rich=ClubLedger.open(CLUB,Long.MAX_VALUE-5,new BudgetAllocation(0,0,Long.MAX_VALUE-5));
        assertThrows(ArithmeticException.class,()->rich.post(new LedgerEntry("p",1,LedgerEntry.Kind.PRIZE,10,"prize")));
    }
}
