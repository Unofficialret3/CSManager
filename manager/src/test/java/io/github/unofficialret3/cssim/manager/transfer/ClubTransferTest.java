package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.transfer.MarketFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class ClubTransferTest {
    static CareerState cmd(CareerState c,CareerCommand command) { return CareerCoordinator.apply(c,command); }
    static long world(CareerState c) { return c.season().finance().ledgers().stream().mapToLong(ClubLedger::cash).sum(); }
    static CareerPlayerId starter() { try { return window().season().world().club(club(2)).activeRoster().get(1); } catch(Exception e) { throw new IllegalStateException(e); } }
    /** Window in which club-02 renewed its starter, signed a free agent as cover and replaced the starter in its lineup when {@code covered}. */
    static CareerState prepared(boolean covered) throws Exception {
        var s=starter();var c=resolve(send(window(),"renew",club(2),s,150_000,8),"r1");
        c=resolve(send(c,"cover",club(2),fa(1),150_000,8),"r2");
        if(covered) {
            var order=new ArrayList<>(c.season().world().club(club(2)).activeRoster());order.set(1,fa(1));
            c=cmd(c,new CareerCommand.SetActiveRoster("cover-lineup",c.revision(),club(2),order,order.getFirst()));
        }
        return c;
    }
    static ContractOffer transfer(CareerState c,String id,ClubId buyer,long fee) throws Exception {
        int w=c.clock().absoluteWeek();return new ContractOffer(id,buyer,starter(),200_000,8,Optional.of(club(2)),fee,w,w+1,c.revision());
    }
    static CareerState offered(CareerState c,ContractOffer o) { return cmd(c,new CareerCommand.SubmitOffer("s-"+o.id(),c.revision(),o)); }
    static CareerState accepted(CareerState c,String id) {
        c=cmd(c,new CareerCommand.AcceptSale("sale-"+id,c.revision(),id));return cmd(c,new CareerCommand.AcceptPlayerTerms("terms-"+id,c.revision(),id));
    }
    @Test void aCompletedTransferMovesOwnerContractAndMoneyAtomically() throws Exception {
        var c=offered(prepared(true),transfer(prepared(true),"t1",club(1),100_000));
        long buyer=c.season().finance().ledger(club(1)).cash(),seller=c.season().finance().ledger(club(2)).cash(),total=world(c);
        c=accepted(c,"t1");
        assertEquals(buyer,c.season().finance().ledger(club(1)).cash(),"consents move no money");assertEquals(Optional.of(club(2)),c.season().world().ownerOf(starter()));
        var done=cmd(c,new CareerCommand.CompleteTransfer("done",c.revision(),"t1"));
        assertEquals(buyer-100_000,done.season().finance().ledger(club(1)).cash());assertEquals(seller+100_000,done.season().finance().ledger(club(2)).cash());assertEquals(total,world(done));
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(starter()));assertFalse(done.season().world().club(club(1)).activeRoster().contains(starter()),"arrives on the bench");
        assertTrue(done.season().world().club(club(1)).registeredRoster().contains(starter()));assertFalse(done.season().world().club(club(2)).registeredRoster().contains(starter()));
        var mine=done.season().contracts().active().stream().filter(x->x.player().equals(starter())).toList();
        assertEquals(1,mine.size());assertEquals(club(1),mine.getFirst().club());assertEquals(5,mine.getFirst().startWeek());assertEquals(13,mine.getFirst().endWeek());assertEquals(200_000,mine.getFirst().weeklyCents());
        assertTrue(done.season().contracts().ended().stream().anyMatch(x->x.player().equals(starter())&&x.club().equals(club(2))),"the old employment is history");
        assertEquals(1,done.season().finance().ledger(club(1)).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.TRANSFER_OUT).count());
        assertEquals(1,done.season().finance().ledger(club(2)).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.TRANSFER_IN).count());
        assertTrue(done.transfers().open().isEmpty());assertTrue(done.transfers().history().stream().anyMatch(o->o.offerId().equals("t1")&&o.accepted()));
        assertSame(done,cmd(done,new CareerCommand.CompleteTransfer("done2",done.revision(),"t1")),"a double commit is a no-op");
    }
    @Test void oneConsentAloneChangesNothingAndBlocksCompletion() throws Exception {
        var c=offered(prepared(true),transfer(prepared(true),"t1",club(1),100_000));
        var sale=cmd(c,new CareerCommand.AcceptSale("sale",c.revision(),"t1"));
        assertEquals(c.season().finance(),sale.season().finance());assertEquals(c.season().world(),sale.season().world());assertEquals(c.season().contracts(),sale.season().contracts());
        assertThrows(IllegalArgumentException.class,()->cmd(sale,new CareerCommand.CompleteTransfer("early",sale.revision(),"t1")),"the player has not agreed");
        assertThrows(IllegalArgumentException.class,()->cmd(c,new CareerCommand.CompleteTransfer("early2",c.revision(),"t1")));
    }
    @Test void anAiSellerWithoutCoverMaySellALineupPlayerAndItsRepairRoundFillsTheSlot() throws Exception {
        var base=prepared(false);var c=accepted(offered(base,transfer(base,"t1",club(1),100_000)),"t1");
        var done=cmd(c,new CareerCommand.CompleteTransfer("done",c.revision(),"t1"));
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(starter()));
        assertEquals(List.of(starter()),RosterService.ineligibleActive(done.season().world(),club(2)),"the sold slot is a visible repair place");
        var repaired=AiRosterPlanner.round(done);
        assertEquals(6,repaired.season().world().club(club(2)).registeredRoster().size(),"the repair round signed a replacement for the sold player");
    }
    @Test void aSellerWithFewerThanFiveRegisteredPlayersCannotSellFromItsLineup() throws Exception {
        var base=window();var c=accepted(offered(base,transfer(base,"t1",club(1),100_000)),"t1");
        assertEquals(5,c.season().world().club(club(2)).registeredRoster().size());
        var done=cmd(c,new CareerCommand.CompleteTransfer("done",c.revision(),"t1"));
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(starter()),"five registered players is enough to sell one");
        var again=done;
        var second=new ContractOffer("t2",club(3),again.season().world().club(club(2)).activeRoster().get(2),200_000,8,Optional.of(club(2)),100_000,again.clock().absoluteWeek(),again.clock().absoluteWeek()+1,again.revision());
        var o2=accepted(offered(again,second),"t2");
        assertThrows(IllegalArgumentException.class,()->cmd(o2,new CareerCommand.CompleteTransfer("done2",o2.revision(),"t2")),"four registered players are too few to sell another from the lineup");
    }
    @Test void aChangedBuyerRosterAfterAcceptanceRejectsWithoutPartialChange() throws Exception {
        var c=accepted(offered(prepared(true),transfer(prepared(true),"t1",club(1),100_000)),"t1");
        c=resolve(send(send(c,"x1",club(1),fa(2),140_000,8),"x2",club(1),fa(3),140_000,8),"fill");
        assertEquals(7,c.season().world().club(club(1)).registeredRoster().size());
        var full=c;assertThrows(IllegalArgumentException.class,()->cmd(full,new CareerCommand.CompleteTransfer("done",full.revision(),"t1")));
        assertEquals(Optional.of(club(2)),full.season().world().ownerOf(starter()));
    }
    @Test void aSecondBuyerCannotBuyTheSamePlayerAfterTheFirstDeal() throws Exception {
        var base=prepared(true);var c=offered(base,transfer(base,"t1",club(1),100_000));c=offered(c,transfer(c,"t2",club(3),120_000));
        c=accepted(accepted(c,"t1"),"t2");long total=world(c);
        var done=cmd(c,new CareerCommand.CompleteTransfer("d1",c.revision(),"t1"));
        assertThrows(IllegalArgumentException.class,()->cmd(done,new CareerCommand.CompleteTransfer("d2",done.revision(),"t2")));
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(starter()));assertEquals(total,world(done));
        assertEquals(1,done.season().contracts().active().stream().filter(x->x.player().equals(starter())).count(),"one employer");
    }
    @Test void clubTransfersAreOnlyLegalInTheWindowAndWithinTheBuyersLimits() throws Exception {
        var inSeason=career(Optional.empty());
        var o=new ContractOffer("t",club(1),new CareerPlayerId("player-006"),200_000,8,Optional.of(club(2)),1000,1,2,inSeason.revision());
        assertThrows(IllegalArgumentException.class,()->cmd(inSeason,new CareerCommand.SubmitOffer("s",inSeason.revision(),o)),"not in the window");
        var base=prepared(true);var full=resolve(send(send(base,"y1",club(1),fa(2),140_000,8),"y2",club(1),fa(3),140_000,8),"fill");
        assertThrows(IllegalArgumentException.class,()->offered(full,transfer(full,"t",club(1),100_000)),"buyer already has seven registered");
        assertThrows(IllegalArgumentException.class,()->offered(base,transfer(base,"huge",club(1),Long.MAX_VALUE/4)),"fee beyond the transfers pot");
    }
}
