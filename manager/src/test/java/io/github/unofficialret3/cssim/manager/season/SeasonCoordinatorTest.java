package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SeasonCoordinatorTest {
    private static SeasonState recordResult(SeasonState state,FixtureId id,ClubId ignored) throws Exception {
        var fixture=state.currentTournament().fixture(id);
        var base=io.github.unofficialret3.cssim.batch.MatchInputs.load("diagnostic",3);var setup=base.setup();
        base=base.withSetup(new io.github.unofficialret3.cssim.engine.core.FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new io.github.unofficialret3.cssim.engine.core.MatchFormat(3,1,1,120,500_000)));
        state=SeasonCoordinator.reconcileMapPool(state,base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
        var prepared=ManagerMatchAdapter.prepare(state.world(),state.development(),fixture,state.controlledClub(),base,state.revision());
        var running=SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin-"+id.value(),state.revision(),prepared));
        var session=new io.github.unofficialret3.cssim.batch.MatchSession(prepared.inputs(),fixture.seed());
        while(!session.engine().isFinished())session.advance(10000,true);
        return SeasonCoordinator.apply(running,new SeasonCommand.FinishMatch("finish-"+id.value(),running.revision(),ManagerMatchAdapter.complete(prepared,session)));
    }

    @Test void worldMonthHasExactly28ResultsAndMajorIsSeededAfter21() throws Exception {
        var rules=PrototypeRulesJson.bundled();var state=SeasonState.initial(42,rules,Optional.empty());
        for(int count=0;count<28;count++) {
            var f=state.nextFixture().orElseThrow();var winner=f.clubA().orElseThrow();
            var before=state;state=recordResult(state,f.id(),winner);
            assertEquals(count+1,state.ranking().history().size());
            assertThrows(IllegalArgumentException.class,()->recordResult(before,new FixtureId("foreign"),winner));
            if(count==20) {
                assertEquals(21,state.ranking().history().size());assertEquals(SeasonPhase.TOURNAMENT_REPORT,state.phase());
                state=SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("week-4",state.revision()));
                assertEquals(state.ranking().ordered().stream().map(e->e.club()).toList(),state.currentTournament().seeding());
            } else if(state.phase()==SeasonPhase.TOURNAMENT_REPORT)state=SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("next-"+count,state.revision()));
        }
        assertEquals(SeasonPhase.SEASON_FINISHED,state.phase());assertEquals(4,state.tournaments().size());
        var finalState=state;assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(finalState,new SeasonCommand.NextWeek("after",finalState.revision())));
    }
    @Test void staleCommandsAreAtomicAndDuplicateNextWeekIsNoOp() throws Exception {
        var s=SeasonState.initial(12,PrototypeRulesJson.bundled(),Optional.empty());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.NextWeek("early",0)));
        var done=s;for(int i=0;i<7;i++){var f=done.nextFixture().orElseThrow();done=recordResult(done,f.id(),f.clubA().orElseThrow());}
        var cmd=new SeasonCommand.NextWeek("next",done.revision());var next=SeasonCoordinator.apply(done,cmd);
        assertSame(next,SeasonCoordinator.apply(next,cmd));var current=next;
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(current,new SeasonCommand.NextWeek("stale",0)));
    }
}
