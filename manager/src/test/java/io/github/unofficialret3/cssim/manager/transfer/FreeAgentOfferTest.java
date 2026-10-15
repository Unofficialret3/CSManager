package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.transfer.MarketFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class FreeAgentOfferTest {
    @Test void theMinimumWageFollowsTheSpecFormulaWithHalfUpRounding() throws Exception {
        assertEquals(135_000,OfferService.minimumWeeklyCents(freeAgent(1,60,50)));
        var rules=TransferRulesJson.bundled();assertEquals(135_000,OfferService.minimumWeeklyCents(freeAgent(1,60,50),rules));
        var half=new CareerPlayer(fa(2),"Half",20,new Attributes(60,60,60,60,60,60,60,60,60,60.005),new io.github.unofficialret3.cssim.engine.core.Disposition(0,0,0),new Personality(50,50,50),io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL);
        assertEquals(135_001,OfferService.minimumWeeklyCents(half),"mean 60.0005 rounds half up");
    }
    @Test void theRuleCardRoundTripsStrictlyAndFreezesTheSpecNumbers() throws Exception {
        var r=TransferRulesJson.bundled();
        assertEquals(8,r.defaultDurationWeeks());assertEquals(4,r.minDurationWeeks());assertEquals(52,r.maxDurationWeeks());assertEquals(4,r.reserveHorizonWeeks());assertEquals(12,r.freeAgentPool());assertEquals(4,r.prospectsPerWindow());
        assertEquals(r,TransferRulesJson.read(TransferRulesJson.write(r)));assertEquals(r.contentHash(),TransferRulesJson.read(TransferRulesJson.write(r)).contentHash());
        String json=TransferRulesJson.write(r);
        assertThrows(IllegalArgumentException.class,()->TransferRulesJson.read(json.replace("\"schemaVersion\":1","\"schemaVersion\":2")));
        assertThrows(IllegalArgumentException.class,()->TransferRulesJson.read(json.replaceFirst("\\{","{\"extra\":1,")));
        assertThrows(IllegalArgumentException.class,()->TransferRulesJson.read(json.replace("\"defaultDurationWeeks\":8","\"defaultDurationWeeks\":\"8\"")));
    }
    @Test void durationsOutsideFourToFiftyTwoAndFeesOnFreeAgentsAreRejectedAtOnce() throws Exception {
        var c=career(Optional.empty());
        assertEquals(1,submit(c,offer("ok4",club(1),fa(1),135_000,4,c)).transfers().open().size());
        assertEquals(1,submit(c,offer("ok52",club(1),fa(1),135_000,52,c)).transfers().open().size());
        assertThrows(IllegalArgumentException.class,()->submit(c,offer("d3",club(1),fa(1),135_000,3,c)));
        assertThrows(IllegalArgumentException.class,()->submit(c,offer("d53",club(1),fa(1),135_000,53,c)));
        assertThrows(IllegalArgumentException.class,()->new ContractOffer("fee",club(1),fa(1),135_000,8,Optional.empty(),1,1,2,c.revision()),"a fee needs a seller");
        assertThrows(IllegalArgumentException.class,()->submit(c,offer("low",club(1),fa(1),134_999,8,c)),"below the minimum wage");
        assertThrows(IllegalArgumentException.class,()->submit(c,offer("owned",club(1),new CareerPlayerId("player-006"),500_000,8,c)),"not a free agent or own player");
    }
    @Test void aSigningBetweenSeriesStartsNowAndBooksTheUnpaidWeekExactlyOnce() throws Exception {
        var c=career(Optional.empty());long cash=c.season().finance().ledger(club(1)).cash();
        var sent=submit(c,offer("o1",club(1),fa(1),135_000,8,c));
        assertEquals(cash,sent.season().finance().ledger(club(1)).cash(),"an offer is neither a contract nor a payment");
        assertEquals(c.season().contracts(),sent.season().contracts());
        var done=resolve(sent,"r1");
        var contract=done.season().contracts().effective(fa(1),1).orElseThrow();
        assertEquals(1,contract.startWeek());assertEquals(9,contract.endWeek());assertEquals(club(1),contract.club());assertEquals(135_000,contract.weeklyCents());
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(fa(1)));
        assertFalse(done.season().world().club(club(1)).activeRoster().contains(fa(1)),"the signing starts on the bench");
        assertEquals(cash-135_000,done.season().finance().ledger(club(1)).cash());
        assertEquals(1,done.season().finance().ledger(club(1)).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.WAGE&&e.id().contains(fa(1).value())).count());
        assertTrue(done.transfers().open().isEmpty());
        var again=resolve(done,"r2");
        assertEquals(done.season().contracts(),again.season().contracts(),"a second resolution creates no second contract");
        assertEquals(done.season().finance().ledger(club(1)).cash(),again.season().finance().ledger(club(1)).cash(),"nor a second payment");
    }
    @Test void aSigningInTheWindowStartsNextWeekWithoutPaymentOrClockMovement() throws Exception {
        var w=window();assertEquals(CareerPhase.TRANSFER_WINDOW,w.phase());long cash=w.season().finance().ledger(club(1)).cash();
        var done=resolve(submit(w,offer("o1",club(1),fa(1),135_000,8,w)),"r1");
        var contract=done.season().contracts().active().stream().filter(x->x.player().equals(fa(1))).findFirst().orElseThrow();
        assertEquals(5,contract.startWeek());assertEquals(13,contract.endWeek());assertEquals(w.clock(),done.clock());
        assertEquals(cash,done.season().finance().ledger(club(1)).cash(),"week five is booked when it opens");
        assertEquals(Optional.of(club(1)),done.season().world().ownerOf(fa(1)));
    }
    @Test void aRenewalStartsWhereTheOldContractEnds() throws Exception {
        var w=window();var starter=w.season().world().club(club(1)).activeRoster().getFirst();
        var done=resolve(submit(w,offer("renew",club(1),starter,150_000,8,w)),"r");
        var renewal=done.season().contracts().active().stream().filter(x->x.player().equals(starter)&&x.id().contains("renew")).findFirst().orElseThrow();
        assertEquals(5,renewal.startWeek());assertEquals(13,renewal.endWeek());assertEquals(2,done.season().contracts().active().stream().filter(x->x.player().equals(starter)).count());
        assertEquals(w.season().finance().ledger(club(1)).cash(),done.season().finance().ledger(club(1)).cash());
        assertEquals(w.season().world().club(club(1)),done.season().world().club(club(1)),"a renewal changes neither lineup nor registration");
    }
    @Test void competingOffersDecideByWageThenDurationThenClubId() throws Exception {
        var c=career(Optional.empty());
        var tie=resolve(send(send(send(c,"a",club(3),fa(1),200_000,8),"b",club(2),fa(1),200_000,8),"c",club(4),fa(1),200_000,6),"r");
        assertEquals(Optional.of(club(2)),tie.season().world().ownerOf(fa(1)),"equal wage and duration: smaller club id");
        var longer=resolve(send(send(c,"a",club(3),fa(1),200_000,8),"b",club(2),fa(1),200_000,10),"r");
        assertEquals(Optional.of(club(2)),longer.season().world().ownerOf(fa(1)));
        var wage=resolve(send(send(c,"a",club(3),fa(1),199_000,6),"b",club(2),fa(1),190_000,20),"r");
        assertEquals(Optional.of(club(3)),wage.season().world().ownerOf(fa(1)),"wage outranks duration");
        assertEquals(1,wage.season().contracts().active().stream().filter(x->x.player().equals(fa(1))).count(),"at most one employer");
        assertEquals(2,wage.transfers().history().size(),"both outcomes are explained");assertTrue(wage.transfers().history().stream().anyMatch(o->!o.accepted()&&o.reason().length()>0));
    }
    @Test void anInvalidResolutionOfAnExpiredOrStaleOrOverflowingOfferChangesNothing() throws Exception {
        var c=career(Optional.empty());
        var sent=submit(c,offer("o",club(1),fa(1),135_000,8,c));
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(sent,new CareerCommand.ResolveOffers("late",sent.revision()-1)),"stale command");
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(sent,new CareerCommand.WithdrawOffer("w",sent.revision(),"nope")),"unknown offer");
        assertThrows(IllegalArgumentException.class,()->submit(c,offer("big",club(1),fa(1),Long.MAX_VALUE,8,c)),"overflow is a rejection");
        var old=new ContractOffer("old",club(1),fa(2),135_000,8,Optional.empty(),0,1,2,c.revision());
        assertEquals(1,submit(c,old).transfers().open().size());
        var withdrawn=CareerCoordinator.apply(sent,new CareerCommand.WithdrawOffer("w",sent.revision(),"o"));
        assertTrue(withdrawn.transfers().open().isEmpty());assertEquals(Optional.empty(),resolve(withdrawn,"r").season().world().ownerOf(fa(1)));
    }
    @Test void aSeventhRegistrantFitsAndAnEighthIsRefused() throws Exception {
        var c=careerFunded(Optional.empty());
        for(int n=1;n<=3;n++)c=send(c,"o"+n,club(1),fa(n),135_000,8);
        var done=resolve(c,"r");
        assertEquals(7,done.season().world().club(club(1)).registeredRoster().size(),"two bench places fill, the third offer is refused");
        assertEquals(1,done.transfers().history().stream().filter(o->!o.accepted()).count());
    }
    @Test void anOfferKeepsItsProvenanceRevisionAfterOtherLegalCommands() throws Exception {
        var c=career(Optional.empty());var first=submit(c,offer("o",club(1),fa(1),135_000,8,c));
        var later=send(first,"p",club(2),fa(2),135_000,8);
        assertTrue(later.revision()>first.revision());assertEquals(c.revision(),later.transfers().open().getFirst().revision());
        var done=resolve(later,"r");assertEquals(Optional.of(club(1)),done.season().world().ownerOf(fa(1)));assertEquals(Optional.of(club(2)),done.season().world().ownerOf(fa(2)));
    }
    @Test void anOfferExpiresAfterItsSubmissionWeek() throws Exception {
        var c=career(Optional.empty());var sent=submit(c,offer("o",club(1),fa(1),135_000,8,c));
        var aged=OfferService.resolve(sent,2);
        assertTrue(aged.transfers().open().isEmpty());assertEquals(Optional.empty(),aged.season().world().ownerOf(fa(1)));
        assertEquals("expired",aged.transfers().history().getFirst().reason());
    }
}
