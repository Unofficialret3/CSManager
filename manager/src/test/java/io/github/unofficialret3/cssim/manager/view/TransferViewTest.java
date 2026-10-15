package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TransferViewTest {
    static final List<String> MAPS=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
    static final ClubId A=new ClubId("club-01");
    static CareerState fresh() throws Exception { return CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.of(A),DevelopmentRulesJson.bundled(),MAPS); }
    /** Every contract of the human club ends in week three, i.e. two weeks after week one. */
    static CareerState expiringSoon() throws Exception {
        var c=fresh();var s=c.season();var list=new ArrayList<PlayerContract>();
        for(var x:s.contracts().active())list.add(x.club().equals(A)?new PlayerContract(x.id(),x.player(),x.club(),1,3,x.weeklyCents()):x);
        return new CareerState(s.withMarketInPlace(s.world(),new ContractState(list,List.of()),s.finance()),c.archive(),c.commands(),c.transfers());
    }
    static CareerState withStaleStarter() throws Exception {
        var c=fresh();var s=c.season();var p=s.world().club(A).activeRoster().get(1);
        return new CareerState(s.withMarketInPlace(RosterService.unregisterForRepair(s.world(),A,p),ContractService.terminate(s.contracts(),p,A,1),s.finance()),c.archive(),c.commands(),c.transfers());
    }
    @Test void expiryWarningsAppearTwoWeeksBeforeTheEndAndOfficeShowsTheAcceptanceReserve() throws Exception {
        var quiet=ContractView.of(fresh(),A);assertEquals(List.of(),quiet.warnings());
        var c=expiringSoon();var view=ContractView.of(c,A);
        assertEquals(5,view.warnings().size());assertTrue(view.warnings().getFirst().contains("week 3"));
        assertEquals(5,view.contracts().size());assertTrue(view.contracts().stream().allMatch(r->r.weeksLeft()==2&&r.entitled()&&r.inLineup()));
        long reserve=OfferService.reserve(c,A,c.season().absoluteWeek()+c.transfers().rules().reserveHorizonWeeks());
        assertEquals(reserve,view.reserveCents());assertEquals(reserve,OfficeView.of(c,A).reserveCents(),"Office and acceptance use one reserve");
        assertEquals(reserve,OfficeView.of(c.season(),A).reserveCents());
    }
    @Test void aMissingStarterIsNamedWithALegalWayOut() throws Exception {
        var c=withStaleStarter();var view=ContractView.of(c,A);var name=c.season().world().player(c.season().world().club(A).activeRoster().get(1)).name();
        assertEquals(CareerPhase.ROSTER_DECISION,view.phase(),"the human club must repair before matches");
        assertEquals(1,view.rosterIssues().size());assertTrue(view.rosterIssues().getFirst().contains(name)&&view.rosterIssues().getFirst().contains("slot 2"));
        assertTrue(view.rosterIssues().getFirst().toLowerCase().contains("free agent"),"the legal way out is stated");
        var roster=RosterView.own(c.season(),A);var line=roster.players().get(1);assertFalse(line.entitled());assertTrue(roster.players().stream().filter(l->l.slot()!=1).allMatch(RosterView.Line::entitled));
    }
    @Test void ownBenchPlayersAreExactAndStrangersAreOnlyEstimates() throws Exception {
        var c=fresh();var s=c.season();var fa=s.world().players().get(40).id();
        var registered=new CareerState(s.withMarketInPlace(RosterService.register(s.world(),A,fa),ContractService.sign(s.contracts(),new PlayerContract("c",fa,A,1,9,140_000)),s.finance()),c.archive(),c.commands(),c.transfers());
        var own=RosterView.own(registered.season(),A);assertEquals(1,own.bench().size());assertNotNull(own.bench().getFirst().attributes());assertFalse(own.bench().getFirst().entitled()==false);
        var view=TransferView.of(registered,A);
        assertEquals(11,view.freeAgents().size(),"the signed player left the market");
        for(var e:view.freeAgents())assertEquals(10,e.attributes().size());
        assertTrue(view.clubs().stream().noneMatch(x->x.club().equals(A)),"the own club is shown exactly elsewhere");
        assertEquals(7,view.clubs().size());assertTrue(view.clubs().stream().allMatch(x->x.players().stream().allMatch(p->p.attributes().size()==10)));
        var components=Arrays.stream(TransferView.ClubRow.class.getRecordComponents()).map(x->x.getName()).toList();assertEquals(List.of("club","name","players"),components);
    }
    @Test void marketAndClubTransferFlagsFollowThePhase() throws Exception {
        var c=fresh();var view=TransferView.of(c,A);assertTrue(view.marketOpen());assertFalse(view.clubTransfersOpen(),"fees only in the window");
        assertEquals(List.of(),view.mail());assertEquals(4,view.coaches().size());
    }
    @Test void mailKeysSeparateBuyerAndSellerPostForTheSameOffer() throws Exception {
        var c=fresh();var s=c.season();var o=new ContractOffer("o1",A,new CareerPlayerId("player-006"),200_000,8,Optional.of(new ClubId("club-02")),0,1,2,c.revision());
        var agreement=new TransferAgreement(o,true,false);var t=new TransferState(c.transfers().rules(),List.of(o),List.of(),List.of(agreement));
        var withMail=c.withTransfers(t);
        var buyer=TransferView.of(withMail,A);var seller=TransferView.of(withMail,new ClubId("club-02"));
        assertEquals(List.of("buy:o1"),buyer.mail().stream().map(TransferView.Mail::key).toList());assertEquals(List.of("sell:o1"),seller.mail().stream().map(TransferView.Mail::key).toList());
        assertTrue(seller.mail().getFirst().sellerAccepted()&&!seller.mail().getFirst().playerAccepted());
    }
}
