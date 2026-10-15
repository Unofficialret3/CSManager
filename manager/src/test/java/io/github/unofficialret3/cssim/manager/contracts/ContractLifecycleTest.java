package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.finance.FinanceService;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.contracts.ContractFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class ContractLifecycleTest {
    static final ClubId A=new ClubId("club-01"),B=new ClubId("club-02");
    static final CareerPlayerId P=new CareerPlayerId("player-001");
    static PlayerContract c(String id,CareerPlayerId p,ClubId club,int from,int to,long wage) { return new PlayerContract(id,p,club,from,to,wage); }
    @Test void aLegacyWageBecomesAContractPaidInWeekFourButNotWeekFive() throws Exception {
        var legacy=fresh().season().finance();var state=ContractState.fromLegacy(legacy);
        assertEquals(legacy.salaries(),ContractService.salaries(state,1));assertEquals(legacy.salaries(),ContractService.salaries(state,4));
        assertEquals(List.of(),ContractService.salaries(state,5));
        assertTrue(state.active().stream().allMatch(x->x.startWeek()==1&&x.endWeek()==5));
    }
    @Test void aFollowUpContractAdjoinsWithoutOverlap() {
        var state=new ContractState(List.of(c("a",P,A,1,5,100_000)),List.of());
        state=ContractService.sign(state,c("b",P,A,5,13,150_000));
        assertEquals(List.of(100_000L),ContractService.salaries(state,4).stream().map(s->s.weeklyCents()).toList());
        assertEquals(List.of(150_000L),ContractService.salaries(state,5).stream().map(s->s.weeklyCents()).toList());
        var s=state;
        assertThrows(IllegalArgumentException.class,()->ContractService.sign(s,c("c",P,B,12,20,100_000)),"second employer overlaps");
        assertThrows(IllegalArgumentException.class,()->ContractService.sign(s,c("a",new CareerPlayerId("player-002"),A,1,5,100_000)),"duplicate id");
    }
    @Test void invalidContractsAreRejected() {
        assertThrows(IllegalArgumentException.class,()->c("x",P,A,5,5,100_000));
        assertThrows(IllegalArgumentException.class,()->c("x",P,A,6,5,100_000));
        assertThrows(IllegalArgumentException.class,()->c("x",P,A,1,5,0));
        assertThrows(IllegalArgumentException.class,()->c("x",P,A,1,5,-1));
        assertThrows(IllegalArgumentException.class,()->new ContractState(List.of(c("a",P,A,1,5,1),c("b",P,B,3,8,1)),List.of()));
    }
    @Test void expiryIsIdempotentAndKeepsHistory() {
        var state=new ContractState(List.of(c("a",P,A,1,5,100_000),c("b",new CareerPlayerId("player-002"),A,1,9,100_000)),List.of());
        assertEquals(List.of("a"),ContractService.expiredBy(state,5).stream().map(PlayerContract::id).toList());
        var once=ContractService.expire(state,5);
        assertEquals(List.of("b"),once.active().stream().map(PlayerContract::id).toList());assertEquals(List.of("a"),once.ended().stream().map(PlayerContract::id).toList());
        assertEquals(once,ContractService.expire(once,5));assertSame(state,ContractService.expire(state,4));
    }
    @Test void eligibilityRequiresAnEffectiveContractWithThatClub() {
        var state=new ContractState(List.of(c("a",P,A,1,5,100_000),c("f",new CareerPlayerId("player-003"),A,5,9,100_000)),List.of());
        assertTrue(ContractService.eligible(state,A,P,4));assertFalse(ContractService.eligible(state,A,P,5));assertFalse(ContractService.eligible(state,B,P,3));
        assertFalse(ContractService.eligible(state,A,new CareerPlayerId("player-003"),4),"a future contract does not entitle yet");
    }
    @Test void aWarningAppearsTwoWeeksBeforeExpiry() {
        var state=new ContractState(List.of(c("a",P,A,1,5,100_000)),List.of());
        assertEquals(List.of(),ContractService.expiring(state,A,2));
        assertEquals(1,ContractService.expiring(state,A,3).size());assertEquals(1,ContractService.expiring(state,A,4).size());assertEquals(List.of(),ContractService.expiring(state,A,5));
        assertEquals(List.of(),ContractService.expiring(state,B,3));
    }
    @Test void anExpiredStarterOpensARosterDecisionThatBlocksMatchesUntilTheHumanReplacesThem() throws Exception {
        var done=weekOneDone();assertEquals(CareerPhase.IN_SEASON,done.phase());
        var opened=nextWeek(done);
        assertEquals(CareerClock.of(1,2),opened.clock());assertEquals(CareerPhase.ROSTER_DECISION,opened.phase());
        var world=opened.season().world();assertEquals(Optional.empty(),world.ownerOf(EXPIRING));
        assertEquals(EXPIRING,world.club(HUMAN).activeRoster().getFirst(),"the repair slot stays visible");
        assertEquals(List.of(EXPIRING),RosterService.ineligibleActive(world,HUMAN));
        assertEquals(Optional.of(HUMAN),world.ownerOf(BENCH),"bench ownership alone is not entitlement to start");
        var fixture=opened.season().nextFixture().orElseThrow();
        var blocked=opened;
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(blocked,new CareerCommand.ApplySeason("b",blocked.revision(),new SeasonCommand.BeginMatch("begin-x",blocked.season().revision(),null))),"matches are locked");
        var club=world.club(HUMAN);var order=new ArrayList<>(club.activeRoster());order.set(0,BENCH);
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(blocked,new CareerCommand.SetActiveRoster("bad",blocked.revision(),HUMAN,order,EXPIRING)),"caller must be active");
        var repaired=CareerCoordinator.apply(opened,new CareerCommand.SetActiveRoster("fix",opened.revision(),HUMAN,order,BENCH));
        assertEquals(CareerPhase.IN_SEASON,repaired.phase());assertTrue(repaired.revision()>opened.revision());
        assertSame(repaired,CareerCoordinator.apply(repaired,new CareerCommand.SetActiveRoster("fix",opened.revision(),HUMAN,order,BENCH)),"duplicate id is a no-op");
        assertNotNull(fixture);
    }
    @Test void aStaleOrForeignActivationIsRejectedWithoutChange() throws Exception {
        var opened=nextWeek(weekOneDone());var club=opened.season().world().club(HUMAN);var order=new ArrayList<>(club.activeRoster());order.set(0,BENCH);
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(opened,new CareerCommand.SetActiveRoster("s",opened.revision()-1,HUMAN,order,BENCH)));
        var foreign=new ArrayList<>(order);foreign.set(1,new CareerPlayerId("player-006"));
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(opened,new CareerCommand.SetActiveRoster("f",opened.revision(),HUMAN,foreign,BENCH)));
    }
}
