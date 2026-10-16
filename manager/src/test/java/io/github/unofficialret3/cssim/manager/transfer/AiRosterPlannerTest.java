package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.transfer.MarketFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class AiRosterPlannerTest {
    /** FUNDED week-one career in which every starter's contract ends in week three, so renewals are due. */
    static CareerState expiring(List<CareerPlayer> market) throws Exception {
        var c=careerWith(Optional.empty(),true,market);var s=c.season();var list=new ArrayList<PlayerContract>();
        for(var x:s.contracts().active())list.add(new PlayerContract(x.id(),x.player(),x.club(),1,3,x.weeklyCents()));
        return new CareerState(rebuilt(s,s.world(),new ContractState(list,List.of()),s.finance()),List.of(),List.of());
    }
    static List<CareerPlayer> market() { var l=new ArrayList<CareerPlayer>();for(int n=1;n<=12;n++)l.add(freeAgent(n,60,50));return l; }
    /** Removes a club's starter at slot index from registration and contracts, as an expiry would. */
    static CareerState expireStarter(CareerState c,ClubId club,int slot) throws Exception {
        var s=c.season();var p=s.world().club(club).activeRoster().get(slot);
        return new CareerState(rebuilt(s,RosterService.unregisterForRepair(s.world(),club,p),ContractService.terminate(s.contracts(),p,club,1),s.finance()),List.of(),List.of());
    }
    @Test void expiringStartersAreRenewedFirstInSlotOrderAtTheMinimumWageAndTheDefaultDuration() throws Exception {
        var c=expiring(market());var plan=AiRosterPlanner.plan(c,club(2));
        var active=c.season().world().club(club(2)).activeRoster();
        assertEquals(5,plan.size());
        for(int i=0;i<5;i++) {
            var cmd=(CareerCommand.SubmitOffer)plan.get(i);var o=cmd.offer();
            assertEquals(active.get(i),o.player());assertEquals(club(2),o.buyer());assertEquals(8+4*(i%3),o.durationWeeks(),"renewals are staggered so a roster does not expire at once");assertTrue(o.seller().isEmpty());assertEquals(0,o.feeCents());
            assertEquals(OfferService.minimumWeeklyCents(c.season().world().player(o.player())),o.weeklyCents());
            assertEquals(c.revision()+i,cmd.revision());assertEquals(cmd.revision(),o.revision(),"provenance matches the revision it is applied at");
        }
        assertEquals(plan,AiRosterPlanner.plan(c,club(2)),"the same state always yields the same commands");
        var applied=c;for(var cmd:plan)applied=CareerCoordinator.apply(applied,cmd);
        applied=CareerCoordinator.apply(applied,new CareerCommand.ResolveOffers("r",applied.revision()));
        assertEquals(10,applied.season().contracts().active().stream().filter(x->x.club().equals(club(2))).count(),"old and renewal contracts");
    }
    @Test void nothingIsPlannedWhileTheRosterIsSecureForAWhile() throws Exception {
        assertEquals(List.of(),AiRosterPlanner.plan(careerFunded(Optional.empty()),club(1)));
    }
    @Test void aHoleIsFilledWithTheBestCandidateByEstimatedLowerBoundThenPriceThenId() throws Exception {
        var m=market();m.set(2,freeAgent(3,80,50));m.set(3,freeAgent(4,80,10));m.set(4,freeAgent(5,80,10));
        var c=expireStarter(careerWith(Optional.empty(),true,m),club(1),1);
        var plan=AiRosterPlanner.plan(c,club(1));
        var offers=plan.stream().filter(x->x instanceof CareerCommand.SubmitOffer).map(x->((CareerCommand.SubmitOffer)x).offer()).toList();
        assertEquals(1,offers.size());assertEquals(fa(4),offers.getFirst().player(),"same skill: cheaper ambition first, then the smaller id");
        assertTrue(plan.getLast() instanceof CareerCommand.SetActiveRoster||plan.size()==1,"lineup follows only once the new contract exists");
    }
    @Test void aMissingCallerIsReplacedByTheBestLeadershipLowerBound() throws Exception {
        var m=market();
        m.set(0,new CareerPlayer(fa(1),"Leader",20,new Attributes(60,60,60,60,60,60,60,60,90,60),new Disposition(0,0,0),new Personality(50,50,50),io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL));
        m.set(1,freeAgent(2,70,50));
        var base=careerWith(Optional.empty(),true,m);var s=base.season();var club=club(1);
        var world=s.world();var contracts=s.contracts();
        for(var p:world.club(club).registeredRoster()) { contracts=ContractService.terminate(contracts,p,club,1);world=RosterService.unregisterForRepair(world,club,p); }
        var wiped=new CareerState(rebuilt(s,world,contracts,s.finance()),List.of(),List.of());
        var first=((CareerCommand.SubmitOffer)AiRosterPlanner.plan(wiped,club).getFirst()).offer();
        assertEquals(fa(1),first.player(),"with the whole roster gone the caller candidate comes first");
    }
    @Test void anUnaffordableCallerReplacementIsADiagnosticFailureNamingClubAndWeek() throws Exception {
        var base=expireStarter(careerWith(Optional.empty(),false,market()),club(1),0);
        var s=base.season();var f=s.finance();var ledgers=new ArrayList<ClubLedger>();
        for(var l:f.ledgers())ledgers.add(l.club().equals(club(1))?new ClubLedger(l.club(),0,new BudgetAllocation(0,0,0),l.entries()):l);
        var poor=new CareerState(rebuilt(s,s.world(),s.contracts(),new FinanceState(ledgers,f.salaries(),f.loans(),f.debt(),f.gameOver(),f.devMode())),List.of(),List.of());
        var failure=assertThrows(IllegalStateException.class,()->AiRosterPlanner.plan(poor,club(1)));
        assertTrue(failure.getMessage().contains("club-01")&&failure.getMessage().contains("week 1"),failure.getMessage());
    }
    @Test void aFullBenchGetsNoImprovementOffer() throws Exception {
        var c=careerFunded(Optional.empty());c=resolve(send(send(c,"a",club(1),fa(1),140_000,8),"b",club(1),fa(2),140_000,8),"r");
        assertEquals(7,c.season().world().club(club(1)).registeredRoster().size());assertEquals(List.of(),AiRosterPlanner.plan(c,club(1)));
    }
    @Test void twoClubsAfterTheSameCandidateEndInOneWinnerAndAFollowUpRoundFixesTheLoser() throws Exception {
        var m=market();m.set(0,freeAgent(1,90,50));
        var c=expireStarter(expireStarter(careerWith(Optional.empty(),true,m),club(1),1),club(2),1);
        var after=AiRosterPlanner.round(c);
        assertEquals(Optional.of(club(1)),after.season().world().ownerOf(fa(1)),"equal offers: the smaller club id wins");
        var again=AiRosterPlanner.round(after);
        for(var club:List.of(club(1),club(2)))assertTrue(again.rosterReady(club),club.value());
        assertEquals(1,again.season().contracts().active().stream().filter(x->x.player().equals(fa(1))).count());
    }
    @Test void theHumanClubIsNeverPlannedFor() throws Exception {
        var c=expireStarter(careerWith(Optional.of(club(1)),true,market()),club(1),1);
        var after=AiRosterPlanner.round(c);assertEquals(c.season().world().club(club(1)),after.season().world().club(club(1)));
    }
    @Test void theSameCandidateCanBePlannedAgainInALaterRoundWithoutIdentityConflicts() throws Exception {
        var c=expireStarter(careerWith(Optional.empty(),true,market()),club(1),1);
        var first=AiRosterPlanner.plan(c,club(1));var applied=c;for(var cmd:first)applied=CareerCoordinator.apply(applied,cmd);
        var offerId=applied.transfers().open().getFirst().id();
        var withdrawn=CareerCoordinator.apply(applied,new CareerCommand.WithdrawOffer("w",applied.revision(),offerId));
        var again=AiRosterPlanner.plan(withdrawn,club(1));var second=withdrawn;for(var cmd:again)second=CareerCoordinator.apply(second,cmd);
        assertEquals(1,second.transfers().open().size());assertNotEquals(offerId,second.transfers().open().getFirst().id(),"every planning round names its offers afresh");
    }
}
