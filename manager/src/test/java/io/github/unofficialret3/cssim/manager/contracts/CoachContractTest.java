package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.match.ManagerMatchAdapter;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.contracts.ContractFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class CoachContractTest {
    static final ClubId A=new ClubId("club-01"),B=new ClubId("club-02");
    static CoachContract coach(String id,ClubId club,String coachId,int from,int to,long wage) { return new CoachContract(id,club,coachId,from,to,wage); }
    static CareerState sign(CareerState c,String id,ClubId club,String coachId,long wage,int weeks) { return CareerCoordinator.apply(c,new CareerCommand.SignCoach(id,c.revision(),club,coachId,wage,weeks)); }
    @Test void theFourPrototypeCandidatesAreFixed() {
        var list=CoachCandidate.catalog();
        assertEquals(List.of("coach-1","coach-2","coach-3","coach-4"),list.stream().map(CoachCandidate::id).toList());
        assertEquals(List.of("Henrik Lindqvist","Marco Bellini","Dmitri Volkov","Ana Ferreira"),list.stream().map(CoachCandidate::name).toList());
        assertEquals("Ana Ferreira",CoachCandidate.nameOf("coach-4"));
        assertEquals(List.of(25.0,50.0,75.0,100.0),list.stream().map(CoachCandidate::quality).toList());
        assertEquals(List.of(Category.ATTRIBUTE,Category.DISPOSITION,Category.MAP_KNOWLEDGE,Category.ATTRIBUTE),list.stream().map(CoachCandidate::specialty).toList());
        assertTrue(list.stream().allMatch(x->x.specialtyQuality()==50));
        assertEquals(List.of(50_000L,75_000L,100_000L,125_000L),list.stream().map(CoachCandidate::minimumWeeklyCents).toList());
    }
    @Test void aClubHasOneCoachAndACoachOneEmployerAtATime() {
        assertThrows(IllegalArgumentException.class,()->new ContractState(List.of(),List.of(),List.of(coach("a",A,"coach-1",1,9,50_000),coach("b",A,"coach-2",5,13,75_000)),List.of()));
        assertThrows(IllegalArgumentException.class,()->new ContractState(List.of(),List.of(),List.of(coach("a",A,"coach-1",1,9,50_000),coach("b",B,"coach-1",8,13,50_000)),List.of()));
        assertEquals(2,new ContractState(List.of(),List.of(),List.of(coach("a",A,"coach-1",1,5,50_000),coach("b",A,"coach-2",5,13,75_000)),List.of()).coaches().size(),"a successor may start when the first ends");
        assertThrows(IllegalArgumentException.class,()->coach("x",A,"coach-1",1,9,0));assertThrows(IllegalArgumentException.class,()->coach("x",A,"coach-1",5,5,1));
    }
    @Test void wagesCoverPlayersAndCoachesAndAssignmentsFollowEffectiveContractsOnly() {
        var p=new PlayerContract("p",new CareerPlayerId("player-001"),A,1,5,100_000);
        var state=new ContractState(List.of(p),List.of(),List.of(coach("c",A,"coach-4",3,7,125_000)),List.of());
        assertEquals(List.of(new WageObligation("player-001",A,100_000)),ContractService.wages(state,1));
        assertEquals(List.of(new WageObligation("player-001",A,100_000),new WageObligation("coach-4",A,125_000)),ContractService.wages(state,4));
        assertEquals(List.of(),StaffService.assignments(state,2),"not started: no bonus");
        var a=StaffService.assignments(state,3);assertEquals(1,a.size());assertEquals(A,a.getFirst().club());assertEquals(100,a.getFirst().quality());assertEquals(Optional.of(Category.ATTRIBUTE),a.getFirst().specialty());assertEquals(50,a.getFirst().specialtyQuality());
        assertEquals(List.of(),StaffService.assignments(state,7),"expired: no bonus");
        var expired=ContractService.expire(state,7);assertTrue(expired.coaches().isEmpty());assertEquals(1,expired.endedCoaches().size());assertEquals(expired,ContractService.expire(expired,7));
    }
    @Test void signingOrTerminatingAPlayerKeepsTheCoachContracts() {
        var state=new ContractState(List.of(),List.of(),List.of(coach("c",A,"coach-1",1,9,50_000)),List.of(coach("old",B,"coach-2",1,3,75_000)));
        var player=new CareerPlayerId("player-001");
        var signed=ContractService.sign(state,new PlayerContract("p",player,A,1,5,100_000));
        assertEquals(state.coaches(),signed.coaches());assertEquals(state.endedCoaches(),signed.endedCoaches());
        var terminated=ContractService.terminate(signed,player,A,3);assertEquals(state.coaches(),terminated.coaches());assertEquals(state.endedCoaches(),terminated.endedCoaches());
    }
    @Test void aSigningUsesTheSameMinimumReserveAndBookingRulesAsAPlayer() throws Exception {
        var c=fresh();long cash=c.season().finance().ledger(A).cash();
        assertThrows(IllegalArgumentException.class,()->sign(c,"low",A,"coach-2",74_999,8),"below the candidate's minimum");
        assertThrows(IllegalArgumentException.class,()->sign(c,"short",A,"coach-2",75_000,3));assertThrows(IllegalArgumentException.class,()->sign(c,"long",A,"coach-2",75_000,53));
        assertThrows(IllegalArgumentException.class,()->sign(c,"ghost",A,"coach-9",75_000,8));
        assertThrows(IllegalArgumentException.class,()->sign(c,"rich",A,"coach-2",900_000,8),"the liquidity reserve decides");
        var done=sign(c,"s1",A,"coach-2",75_000,8);
        var contract=done.season().contracts().coaches().getFirst();assertEquals(1,contract.startWeek());assertEquals(9,contract.endWeek());assertEquals("coach-2",contract.coachId());
        assertEquals(cash-75_000,done.season().finance().ledger(A).cash(),"the unpaid current week is booked once");
        assertEquals(1,done.season().finance().ledger(A).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.WAGE&&e.id().equals("wage-w1-coach-2")).count());
        assertThrows(IllegalArgumentException.class,()->sign(done,"s2",A,"coach-3",100_000,8),"one coach per club");
        assertThrows(IllegalArgumentException.class,()->sign(done,"s3",B,"coach-2",75_000,8),"the coach already has an employer");
        assertSame(done,CareerCoordinator.apply(done,new CareerCommand.SignCoach("s1",c.revision(),A,"coach-2",75_000,8)),"same id is a no-op");
        assertEquals(List.of(),StaffService.assignments(c.season().contracts(),1));assertEquals(1,StaffService.assignments(done.season().contracts(),1).size());
        assertTrue(io.github.unofficialret3.cssim.manager.transfer.OfferService.reserve(done,A,5)>io.github.unofficialret3.cssim.manager.transfer.OfferService.reserve(c,A,5),"the coach's future wages are part of the reserve");
    }
    @Test void aReleaseEndsFutureDutiesAtOnceWithoutRefundAndFreezeKeepsTheWeekAssignment() throws Exception {
        var c=sign(fresh(),"s1",A,"coach-2",75_000,8);long cash=c.season().finance().ledger(A).cash();
        var released=CareerCoordinator.apply(c,new CareerCommand.ReleaseCoach("r1",c.revision(),A));
        assertEquals(cash,released.season().finance().ledger(A).cash(),"no refund of the booked week");
        assertEquals(List.of(),ContractService.wages(released.season().contracts(),2).stream().filter(w->w.payeeId().startsWith("coach")).toList(),"no further duty");
        assertEquals(2,released.season().contracts().endedCoaches().getFirst().endWeek());
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(released,new CareerCommand.ReleaseCoach("r2",released.revision(),A)),"nobody left to release");
        var rehired=sign(released,"s2",A,"coach-3",100_000,8);assertEquals("coach-3",rehired.season().contracts().coaches().getFirst().coachId());
    }
    @Test void theAssignmentIsFrozenAtTheFirstSeriesAndALaterHireStartsNextWeek() throws Exception {
        var c=sign(fresh(),"s1",A,"coach-4",125_000,8);var s=c.season();var fixture=s.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),content(),s.revision());
        var running=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("b",c.revision(),new SeasonCommand.BeginMatch("begin",s.revision(),prepared)));
        assertEquals(1,running.season().trainingCoaches().size());assertEquals(100,running.season().trainingCoaches().getFirst().quality());
        var none=fresh();var s0=none.season();var f0=s0.nextFixture().orElseThrow();
        var p0=ManagerMatchAdapter.prepare(s0.world(),s0.development(),f0,s0.controlledClub(),content(),s0.revision());
        var run0=CareerCoordinator.apply(none,new CareerCommand.ApplySeason("b0",none.revision(),new SeasonCommand.BeginMatch("begin0",s0.revision(),p0)));
        assertEquals(List.of(),run0.season().trainingCoaches(),"no paid contract, no bonus");
        // Once the week is frozen a new coach would not train anyone this week, so the contract starts next week.
        var report=run0;var session=new MatchSession(p0.inputs(),f0.seed());while(!session.engine().isFinished())session.advance(10_000,true);
        report=CareerCoordinator.apply(report,new CareerCommand.ApplySeason("f0",report.revision(),new SeasonCommand.FinishMatch("finish0",report.season().revision(),ManagerMatchAdapter.complete(p0,session))));
        var late=sign(report,"late",A,"coach-1",50_000,8);long before=report.season().finance().ledger(A).cash();
        assertEquals(2,late.season().contracts().coaches().getFirst().startWeek());assertEquals(before,late.season().finance().ledger(A).cash(),"no wage for a week without effect");
    }
}
