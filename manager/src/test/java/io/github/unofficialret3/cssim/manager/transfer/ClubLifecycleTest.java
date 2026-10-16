package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.transfer.MarketFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class ClubLifecycleTest {
    static CareerState release(CareerState c,String id,ClubId club,CareerPlayerId p) { return CareerCoordinator.apply(c,new CareerCommand.ReleasePlayer(id,c.revision(),club,p)); }
    static CareerState benchSigning(CareerState c,ClubId club,CareerPlayerId fa,long wage) { return resolve(send(c,"b-"+fa.value(),club,fa,wage,52),"r-"+fa.value()); }
    @Test void releasingABenchPlayerEndsHisFutureWagesWithoutRefundOrSeverance() throws Exception {
        var c=benchSigning(careerFunded(Optional.empty()),club(1),fa(1),300_000);long cash=c.season().finance().ledger(club(1)).cash();long reserve=OfferService.reserve(c,club(1),5);
        var done=release(c,"rel",club(1),fa(1));
        assertEquals(Optional.empty(),done.season().world().ownerOf(fa(1)));assertEquals(cash,done.season().finance().ledger(club(1)).cash(),"no refund of the paid week and no severance");
        assertEquals(1,done.season().contracts().ended().stream().filter(x->x.player().equals(fa(1))&&x.endWeek()==2).count(),"the contract ends after the paid week");
        assertTrue(OfferService.reserve(done,club(1),5)<reserve);assertTrue(done.revision()>c.revision());
        assertSame(done,CareerCoordinator.apply(done,new CareerCommand.ReleasePlayer("rel",c.revision(),club(1),fa(1))),"the same id is a no-op");
        assertTrue(TransferView(done).contains(fa(1)),"he is a free agent again");
    }
    private static List<CareerPlayerId> TransferView(CareerState c) { return c.season().world().players().stream().map(CareerPlayer::id).filter(id->c.season().world().ownerOf(id).isEmpty()).toList(); }
    @Test void releasingAStarterLeavesAVisibleRepairSlotAndForeignOrUnknownPlayersAreRefused() throws Exception {
        var c=careerFunded(Optional.of(club(1)));var starter=c.season().world().club(club(1)).activeRoster().get(2);
        var done=release(c,"rel",club(1),starter);assertEquals(CareerPhase.ROSTER_DECISION,done.phase());assertTrue(done.season().world().club(club(1)).activeRoster().contains(starter));
        var foreign=c.season().world().club(club(2)).activeRoster().getFirst();
        assertThrows(IllegalArgumentException.class,()->release(c,"x",club(1),foreign));assertThrows(IllegalArgumentException.class,()->release(c,"y",club(1),new CareerPlayerId("ghost")));
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(c,new CareerCommand.ReleasePlayer("z",c.revision()-1,club(1),starter)),"stale");
    }
    @Test void aRebootedAiClubKeepsItsHistoryButStartsAgainWithoutPlayersDebtsOrOffersAndWithTheInjection() throws Exception {
        var c=careerFunded(Optional.of(club(1)));c=resolve(send(c,"o",club(2),fa(1),150_000,8),"r");
        var s=c.season();long cash=s.finance().ledger(club(2)).cash();var old=s.world().club(club(2));
        var open=send(c,"bid",club(3),fa(2),150_000,8);var rebooted=CareerCoordinator.apply(open,new CareerCommand.RebootClub("rb",open.revision(),club(2)));
        var r=rebooted.season();var club=r.world().club(club(2));
        assertTrue(club.registeredRoster().isEmpty());assertNotEquals(old.name(),club.name());assertEquals(old.id(),club.id());
        assertTrue(r.contracts().forClub(club(2)).isEmpty());assertTrue(r.contracts().ended().stream().anyMatch(x->x.club().equals(club(2))&&x.player().equals(fa(1))));
        long start=r.rules().finance().startCash();assertEquals(start,r.finance().ledger(club(2)).cash());
        var injection=r.finance().ledger(club(2)).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.INJECTION).toList();assertEquals(1,injection.size());assertEquals(start-cash,injection.getFirst().amount());
        assertTrue(r.finance().loans().stream().noneMatch(l->l.club().equals(club(2))&&!l.repaid()));
        assertEquals(1,rebooted.transfers().open().size(),"offers of other clubs stay, only the dissolved club's are cancelled");
        assertTrue(rebooted.transfers().history().stream().anyMatch(h->h.offerId().startsWith("reboot-club-02")&&h.reason().contains("rebooted")));
        for(var other:r.world().clubs())if(!other.id().equals(club(2)))assertEquals(s.world().club(other.id()),other);
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(rebooted,new CareerCommand.RebootClub("rb2",rebooted.revision(),club(1))),"the human club is never dissolved");
        assertSame(rebooted,CareerCoordinator.apply(rebooted,new CareerCommand.RebootClub("rb",open.revision(),club(2))));
    }
    @Test void aClubWithNothingLeftNoLongerStopsTheWorldButIsRebootedAndRefilled() throws Exception {
        var base=careerWith(Optional.empty(),false,AiRosterPlannerTest.market());var s=base.season();var p=s.world().club(club(1)).activeRoster().get(1);
        var ledgers=new ArrayList<ClubLedger>();for(var l:s.finance().ledgers())ledgers.add(l.club().equals(club(1))?new ClubLedger(l.club(),0,new BudgetAllocation(0,0,0),l.entries()):l);
        var f=s.finance();var poor=new CareerState(rebuilt(s,RosterService.unregisterForRepair(s.world(),club(1),p),ContractService.terminate(s.contracts(),p,club(1),1),new FinanceState(ledgers,f.salaries(),f.loans(),f.debt(),f.gameOver(),f.devMode())),List.of(),List.of());
        assertThrows(AiRosterPlanner.Distress.class,()->AiRosterPlanner.plan(poor,club(1)));
        var after=poor;for(int i=0;i<3;i++)after=AiRosterPlanner.round(after);
        assertTrue(after.transfers().history().stream().anyMatch(h->h.offerId().startsWith("reboot-club-01")));assertTrue(after.rosterReady(club(1)),"the new club got its players back from the market");
    }
    @Test void anExpensiveBenchPlayerIsReleasedBeforeTheClubIsGivenUp() throws Exception {
        var c=benchSigning(careerFunded(Optional.empty()),club(1),fa(1),420_000);var s=c.season();var hole=s.world().club(club(1)).activeRoster().get(1);
        // Leave 1,900,000 cents: not enough for the bench wage's reserve plus a replacement, enough for a replacement alone.
        var ledgers=new ArrayList<ClubLedger>();for(var l:s.finance().ledgers())ledgers.add(l.club().equals(club(1))?new ClubLedger(l.club(),2_000_000,new BudgetAllocation(0,0,2_000_000),l.entries()):l);
        var f=s.finance();var stressed=new CareerState(rebuilt(s,RosterService.unregisterForRepair(s.world(),club(1),hole),ContractService.terminate(s.contracts(),hole,club(1),1),new FinanceState(ledgers,f.salaries(),f.loans(),f.debt(),f.gameOver(),f.devMode())),List.of(),List.of());
        var after=AiRosterPlanner.round(stressed);for(int i=0;i<2;i++)after=AiRosterPlanner.round(after);
        assertTrue(after.transfers().history().stream().noneMatch(h->h.offerId().startsWith("reboot-")),"releasing the expensive player was enough");
        assertEquals(Optional.empty(),after.season().world().ownerOf(fa(1)),"the expensive bench player was let go");assertTrue(after.rosterReady(club(1)));
    }
    @Test void settleFillsEveryHoleEvenWhenACubsCashOnlyAllowsOneSigningPerRound() throws Exception {
        var base=careerWith(Optional.empty(),false,AiRosterPlannerTest.market());var s=base.season();var world=s.world();var contracts=s.contracts();
        for(var p:world.club(club(1)).registeredRoster()) { contracts=ContractService.terminate(contracts,p,club(1),1);world=RosterService.unregisterForRepair(world,club(1),p); }
        var ledgers=new ArrayList<ClubLedger>();for(var l:s.finance().ledgers())ledgers.add(l.club().equals(club(1))?new ClubLedger(l.club(),1_000_000,new BudgetAllocation(0,0,1_000_000),l.entries()):l);
        var f=s.finance();var wiped=new CareerState(rebuilt(s,world,contracts,new FinanceState(ledgers,f.salaries(),f.loans(),f.debt(),f.gameOver(),f.devMode())),List.of(),List.of());
        assertFalse(wiped.rosterReady(club(1)));
        var settled=AiRosterPlanner.settle(wiped);
        for(var club:settled.season().world().clubs())assertTrue(settled.rosterReady(club.id()),club.id().value());
    }
}
