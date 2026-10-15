package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.transfer.OfferService;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Controller-level checks of the market actions; no JavaFX is started, so these do not prove the real screens. */
class TransferControllerTest {
    static final ClubId HUMAN=new ClubId("club-01");
    static ManagerController controller() throws Exception {
        var content=ManagerControllerTest.content();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return new ManagerController(CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.of(HUMAN),DevelopmentRulesJson.bundled(),maps),content);
    }
    static CareerPlayerId freeAgent(ManagerController c,int n) { return new CareerPlayerId(String.format("free-agent-%02d",n)); }
    /** Plays the whole season through the controller: background series, the human club's series on INSTANT, acknowledgements. */
    static void playSeason(ManagerController c) {
        while(c.state().phase()!=SeasonPhase.SEASON_FINISHED) {
            switch(c.state().phase()) {
                case MATCH_PENDING -> {
                    if(c.humanPlaysNext()) { var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);ManagerControllerTest.drain(live.session());c.complete(); }
                    else c.playBackground();
                }
                case TOURNAMENT_REPORT -> c.nextWeek();
                default -> throw new IllegalStateException("Unexpected "+c.state().phase());
            }
        }
    }
    @Test void aFreeAgentOfferChecksTheBudgetThenSignsToTheBenchAndCanBeActivated() throws Exception {
        var c=controller();var fa=freeAgent(c,1);long cash=c.state().finance().ledger(HUMAN).cash();var before=c.career();
        assertThrows(IllegalArgumentException.class,()->c.offer(fa,5_000_000,8),"beyond the liquidity reserve");
        assertSame(before,c.career(),"a rejected action changes nothing");
        long minimum=OfferService.minimumWeeklyCents(c.state().world().player(fa));
        var offer=c.offer(fa,minimum,8);assertEquals(cash,c.state().finance().ledger(HUMAN).cash(),"an offer is no payment");
        assertEquals(1,c.market().mail().size());
        long revision=c.career().revision();c.resolveOffers();assertTrue(c.career().revision()>revision);
        long paid=c.state().finance().ledger(HUMAN).cash();assertEquals(cash-minimum,paid);
        c.resolveOffers();assertEquals(paid,c.state().finance().ledger(HUMAN).cash(),"a double click pays nothing twice");
        assertEquals(1,c.state().contracts().active().stream().filter(x->x.player().equals(fa)).count());
        var club=c.state().world().club(HUMAN);assertFalse(club.activeRoster().contains(fa));assertTrue(c.roster().bench().stream().anyMatch(l->l.id().equals(fa)));
        var order=new ArrayList<>(club.activeRoster());order.set(1,fa);c.setActiveRoster(order,club.designatedIgl());
        assertTrue(c.state().world().club(HUMAN).activeRoster().contains(fa));assertTrue(c.roster().players().stream().allMatch(l->l.entitled()));
        assertNotNull(offer);
    }
    @Test void officeShowsTheSameReserveAcceptanceUses() throws Exception {
        var c=controller();int through=c.state().absoluteWeek()+c.career().transfers().rules().reserveHorizonWeeks();
        assertEquals(OfferService.reserve(c.career(),HUMAN,through),c.office().reserveCents());assertEquals(c.office().reserveCents(),c.contracts().reserveCents());
    }
    @Test void aRunningSeriesLocksTheMarket() throws Exception {
        var c=controller();c.playBackground();var fa=freeAgent(c,1);
        var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.WATCH);var before=c.career();
        assertThrows(IllegalArgumentException.class,()->c.offer(fa,OfferService.minimumWeeklyCents(c.state().world().player(fa)),8));
        assertThrows(IllegalArgumentException.class,c::resolveOffers);
        assertThrows(IllegalArgumentException.class,()->c.signCoach("coach-1",50_000,8));
        assertSame(before,c.career());assertNotNull(live);
    }
    @Test void aCoachIsPaidFromSigningAndReleasedWithoutRefund() throws Exception {
        var c=controller();long cash=c.state().finance().ledger(HUMAN).cash();c.signCoach("coach-2",75_000,8);
        assertEquals(cash-75_000,c.state().finance().ledger(HUMAN).cash());assertTrue(c.contracts().coach().isPresent());
        c.releaseCoach();assertEquals(cash-75_000,c.state().finance().ledger(HUMAN).cash());        assertEquals(2,c.state().contracts().endedCoaches().getFirst().endWeek());
    }
    @Test void aTransferWindowSaleNeedsBothConsentsBeforeTheAtomicCommit() throws Exception {
        var c=controller();playSeason(c);assertEquals(CareerPhase.TRANSFER_WINDOW,c.career().phase());
        var s=c.state();var seller=new ClubId("club-02");var star=s.world().club(seller).activeRoster().get(1);
        // Give the seller a contracted bench player so it can replace the sold starter in its lineup.
        var cover=new CareerPlayerId("free-agent-01");
        var season=s.withMarketInPlace(RosterService.register(s.world(),seller,cover),ContractService.sign(s.contracts(),new PlayerContract("cover",cover,seller,5,13,140_000)),s.finance());
        var window=new ManagerController(c.career().withSeasonInPlace(season),ManagerControllerTest.content());
        long buyerCash=window.state().finance().ledger(HUMAN).cash(),sellerCash=window.state().finance().ledger(seller).cash();
        long wage=OfferService.minimumWeeklyCents(window.state().world().player(star));
        long asking=4*window.state().contracts().active().stream().filter(x->x.player().equals(star)).mapToLong(PlayerContract::weeklyCents).max().orElseThrow();
        window.reallocate(new io.github.unofficialret3.cssim.manager.finance.BudgetAllocation(buyerCash,0,0));
        var offer=window.offerTransfer(star,seller,asking,wage,8);
        assertThrows(IllegalArgumentException.class,()->window.completeTransfer(offer.id()),"no consent yet");
        assertThrows(IllegalArgumentException.class,()->window.acceptSale(offer.id()),"the human club is not the seller");
        window.askClubs();
        assertEquals(buyerCash,window.state().finance().ledger(HUMAN).cash(),"consents move no money");
        long revision=window.career().revision();window.completeTransfer(offer.id());assertTrue(window.career().revision()>revision);
        assertEquals(Optional.of(HUMAN),window.state().world().ownerOf(star));
        assertEquals(buyerCash-asking,window.state().finance().ledger(HUMAN).cash());assertEquals(sellerCash+asking,window.state().finance().ledger(seller).cash());
        var after=window.career();window.completeTransfer(offer.id());assertSame(after,window.career(),"a double commit is a no-op");
        assertTrue(window.market().clubTransfersOpen());
    }
}
