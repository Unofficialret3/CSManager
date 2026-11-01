package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** The human club can sell a player to an AI club for the value-based fee. */
public class SaleTest {
    static final ClubId ME=new ClubId("club-25");
    static CareerState withBenchPlayer() throws Exception {
        var start=LargeWorldCareerTest.start(Optional.of(ME));var c=start;var fa=start.season().world().players().stream().filter(p->start.season().world().ownerOf(p.id()).isEmpty()).findFirst().orElseThrow();
        int now=c.season().absoluteWeek();
        var offer=new ContractOffer("fa-1",ME,fa.id(),OfferService.minimumWeeklyCents(c,fa,ME)*2,26,Optional.empty(),0,now,now+1,c.revision());
        c=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("s-fa",c.revision(),offer));
        c=CareerCoordinator.apply(c,new CareerCommand.ResolveOffers("resolve",c.revision()));
        assertEquals(Optional.of(ME),c.season().world().ownerOf(fa.id()),"the free agent signed");
        return c;
    }
    @Test void aBenchPlayerCanBeSoldToABiddingClubAndTheFeeArrives() throws Exception {
        var base=withBenchPlayer();var c=base;var bench=base.season().world().club(ME).registeredRoster().stream().filter(p->!base.season().world().club(ME).activeRoster().contains(p)).findFirst().orElseThrow();
        var bids=SaleService.bids(c,bench);assertFalse(bids.isEmpty(),"someone can pay for him in the break-week window");
        var bid=bids.getFirst();assertTrue(bid.feeCents()>0);long cash=c.season().finance().ledger(ME).cash();long theirs=c.season().finance().ledger(bid.buyer()).cash();
        int now=c.season().absoluteWeek();
        var offer=new ContractOffer("sale-1",bid.buyer(),bench,bid.weeklyCents(),bid.weeks(),Optional.of(ME),bid.feeCents(),now,now+1,c.revision());
        c=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("s1",c.revision(),offer));
        c=CareerCoordinator.apply(c,new CareerCommand.AcceptSale("a1",c.revision(),"sale-1"));
        c=CareerCoordinator.apply(c,new CareerCommand.AcceptPlayerTerms("t1",c.revision(),"sale-1"));
        c=CareerCoordinator.apply(c,new CareerCommand.CompleteTransfer("c1",c.revision(),"sale-1"));
        assertEquals(Optional.of(bid.buyer()),c.season().world().ownerOf(bench));
        assertEquals(cash+bid.feeCents(),c.season().finance().ledger(ME).cash());assertEquals(theirs-bid.feeCents(),c.season().finance().ledger(bid.buyer()).cash());
    }
    @Test void aPlayerInTheLineupCannotBeCompletedAndThereAreNoBidsOutsideTheWindowOrForForeignPlayers() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));var starter=c.season().world().club(ME).activeRoster().getFirst();
        var bids=SaleService.bids(c,starter);assertFalse(bids.isEmpty());
        var bid=bids.getFirst();int now=c.season().absoluteWeek();
        var offer=new ContractOffer("sale-2",bid.buyer(),starter,bid.weeklyCents(),bid.weeks(),Optional.of(ME),bid.feeCents(),now,now+1,c.revision());
        var sent=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("s2",c.revision(),offer));
        var agreed=CareerCoordinator.apply(CareerCoordinator.apply(sent,new CareerCommand.AcceptSale("a2",sent.revision(),"sale-2")),new CareerCommand.AcceptPlayerTerms("t2",sent.revision()+1,"sale-2"));
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(agreed,new CareerCommand.CompleteTransfer("c2",agreed.revision(),"sale-2")),"the slot must be covered first");
        var other=c.season().world().club(new ClubId("club-01")).registeredRoster().getFirst();
        assertTrue(SaleService.bids(c,other).isEmpty(),"not his player");
        var inSeason=LargeWorldCareerTest.nextWeek(LargeWorldCareerTest.nextWeek(LargeWorldCareerTest.nextWeek(c)));
        assertTrue(SaleService.bids(inSeason,starter).isEmpty(),"the window is closed in a week with series");
    }
}
