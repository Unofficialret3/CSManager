package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.batch.MatchSession;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class MatchCompletionTest {
    @Test void officialResultCannotBeConstructedThroughPublicApi() {
        assertEquals(0,CompletedSeries.class.getConstructors().length,"Only the validated adapter may construct an official result");
    }

    @Test void officialCompletionIsAtomicIdempotentAndRejectsConflicts() throws Exception {
        var state=SeasonState.initial(23,PrototypeRulesJson.bundled(),Optional.empty());var f=state.nextFixture().orElseThrow();
        var p=ManagerMatchAdapter.prepare(state.world(),f,state.controlledClub(),ManagerMatchAdapterTest.shortInputs(),state.revision());
        var running=SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin",state.revision(),p));
        var session=new MatchSession(p.inputs(),f.seed());ManagerMatchAdapterTest.finish(session,10000);var result=ManagerMatchAdapter.complete(p,session);
        assertThrows(IllegalArgumentException.class,()->MatchCompletion.apply(state,p,result));
        var next=MatchCompletion.apply(running,p,result);assertEquals(1,next.ranking().history().size());assertEquals(1,next.results().size());
        assertSame(next,MatchCompletion.apply(next,p,result));
        var conflicting=new CompletedSeries(result.fixtureId(),result.snapshotHash(),result.winner(),result.scoreA(),result.scoreB(),result.players(),"a".repeat(64),result.replayJson());
        assertThrows(IllegalArgumentException.class,()->MatchCompletion.apply(next,p,conflicting));
        var stale=ManagerMatchAdapter.prepare(state.world(),f,state.controlledClub(),ManagerMatchAdapterTest.shortInputs(),99);
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("stale",state.revision(),stale)));
        var foreign=new CompletedSeries(result.fixtureId(),"b".repeat(64),result.winner(),result.scoreA(),result.scoreB(),result.players(),result.eventHash(),result.replayJson());
        assertThrows(IllegalArgumentException.class,()->MatchCompletion.apply(running,p,foreign));
        assertEquals(0,running.ranking().history().size());
    }
}
