package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** A lineup player bought from an AI club in a break week must leave that club repaired, not in a chain of remedy sales and reboots. */
public class AiSaleRepairTest {
    static final ClubId ME=new ClubId("club-25");
    @Test void anAiClubThatSoldAStarterRepairsItsLineupWithoutRemedySalesOrReboots() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));
        var seller=c.season().world().clubs().stream().filter(x->!x.id().equals(ME)).findFirst().orElseThrow();
        var player=seller.activeRoster().get(1);
        var offer=c.season().world().club(ME).registeredRoster().size()>=7?null:new ContractOffer("buy-1",ME,player,AiRosterPlanner.askingFee(c,seller.id(),player)>0?OfferService.minimumWeeklyCents(c,c.season().world().player(player),ME):0,8,Optional.of(seller.id()),AiRosterPlanner.askingFee(c,seller.id(),player),c.season().absoluteWeek(),c.season().absoluteWeek()+1,c.revision());
        assertNotNull(offer);
        var refusal=AiRosterPlanner.refusalReason(c,seller.id(),player,offer.feeCents());
        c=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("s-buy-1",c.revision(),offer));
        c=AiRosterPlanner.answerTransfers(c);
        assertTrue(refusal.isEmpty(),"this fixture is meant to be a sale the club accepts: "+refusal);
        c=CareerCoordinator.apply(c,new CareerCommand.CompleteTransfer("done-1",c.revision(),"buy-1"));
        assertEquals(Optional.of(ME),c.season().world().ownerOf(player));
        var settled=AiRosterPlanner.settle(c);
        long reboots=settled.transfers().history().stream().filter(h->h.offerId().startsWith("reboot")).count();
        long remedySales=settled.transfers().history().stream().filter(h->h.offerId().contains("-sale-")).count();
        assertEquals(0,reboots,"one sale must not lead to a reboot");assertEquals(0,remedySales,"one sale must not start remedy sales");
        var sc=settled.season();var club=sc.world().club(seller.id());int next=sc.absoluteWeek()+1;
        assertTrue(io.github.unofficialret3.cssim.manager.world.RosterService.ineligibleActive(sc.world(),seller.id()).isEmpty(),"no unregistered player stays in the lineup");
        assertTrue(club.activeRoster().stream().allMatch(p->io.github.unofficialret3.cssim.manager.contracts.ContractService.eligible(sc.contracts(),seller.id(),p,next)),"all five can play when the next week opens");
    }
    @Test void theHumanClubCannotForceAnAiClubsConsentBelowItsAskingFee() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));
        var seller=c.season().world().clubs().stream().filter(x->!x.id().equals(ME)).findFirst().orElseThrow();var player=seller.activeRoster().get(1);
        long ask=AiRosterPlanner.askingFee(c,seller.id(),player);assertTrue(ask>0);
        var cheap=new ContractOffer("cheap",ME,player,OfferService.minimumWeeklyCents(c,c.season().world().player(player),ME),8,Optional.of(seller.id()),ask/2,c.season().absoluteWeek(),c.season().absoluteWeek()+1,c.revision());
        var sent=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("s-cheap",c.revision(),cheap));
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(sent,new CareerCommand.AcceptSale("force",sent.revision(),"cheap")),"a command stream cannot buy below the asking fee");
        var fine=new ContractOffer("fine",ME,player,cheap.weeklyCents(),8,Optional.of(seller.id()),ask,c.season().absoluteWeek(),c.season().absoluteWeek()+1,c.revision());
        var ok=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("s-fine",c.revision(),fine));
        assertDoesNotThrow(()->CareerCoordinator.apply(ok,new CareerCommand.AcceptSale("ok",ok.revision(),"fine")));
    }
    @Test void releasingAPlayerCostsTheHumanClubUpToFourWeeksOfWageAndIsFreeForAiClubs() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));var mine=c.season().world().club(ME).registeredRoster().getFirst();
        long weekly=c.season().contracts().active().stream().filter(x->x.player().equals(mine)&&x.club().equals(ME)).findFirst().orElseThrow().weeklyCents();
        long cash=c.season().finance().ledger(ME).cash();
        var released=CareerCoordinator.apply(c,new CareerCommand.ReleasePlayer("rel-1",c.revision(),ME,mine));
        assertEquals(cash-4*weekly,released.season().finance().ledger(ME).cash(),"four weeks of wage are paid off");
        assertFalse(released.season().world().club(ME).registeredRoster().contains(mine));
        var other=c.season().world().clubs().stream().filter(x->!x.id().equals(ME)).findFirst().orElseThrow();var theirs=other.registeredRoster().getFirst();long theirCash=c.season().finance().ledger(other.id()).cash();
        var aiReleased=CareerCoordinator.apply(c,new CareerCommand.ReleasePlayer("rel-2",c.revision(),other.id(),theirs));
        assertEquals(theirCash,aiReleased.season().finance().ledger(other.id()).cash(),"AI releases (financial distress) stay free");
    }
}
