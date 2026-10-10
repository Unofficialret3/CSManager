package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ManagerMatchAdapterTest {
    static MatchInputs shortInputs() throws Exception {
        var i=MatchInputs.load("diagnostic",3);var s=i.setup();
        return i.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,500_000)));
    }
    static void finish(MatchSession s,int budget) {
        int iterations=0;while(!s.engine().isFinished()){s.advance(budget,true);assertTrue(++iterations<100_000);}
    }
    @Test void freezesAllSevenMapsWithControlledClubAndCareerIds() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var f=TournamentPlanner.regular(1,world,42).nextFixture().orElseThrow();
        var p=ManagerMatchAdapter.prepare(world,f,Optional.of(f.clubB().orElseThrow()),shortInputs(),0);
        assertEquals(f.clubB().orElseThrow(),p.clubA());assertEquals(10,p.playerIds().size());assertEquals(7,p.inputs().setup().mapPool().size());
        var club=world.club(p.clubA());
        for(var map:p.inputs().setup().mapPool())for(int slot=0;slot<5;slot++) {
            var career=world.player(club.activeRoster().get(slot));var actor=map.players().get(slot);
            assertEquals(career.attributes(),actor.attributes());assertEquals(career.disposition(),actor.disposition());assertEquals(career.id(),p.playerIds().get(actor.id()));
            assertEquals(career.id().equals(club.designatedIgl()),actor.isDesignatedIgl());
            assertEquals(world.player(club.designatedIgl()).iglProfile(),map.tactics().profiles().get(actor.side()));
        }
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.prepare(world,f,Optional.of(new ClubId("absent")),shortInputs(),0));
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.complete(p,new MatchSession(p.inputs(),f.seed())));
    }
    @Test void reloadingEquivalentPoliciesKeepsSnapshotIdentity() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var f=TournamentPlanner.regular(1,world,42).nextFixture().orElseThrow();
        var a=ManagerMatchAdapter.prepare(world,f,Optional.empty(),shortInputs(),0);
        var b=ManagerMatchAdapter.prepare(world,f,Optional.empty(),shortInputs(),0);
        assertEquals(a.snapshotHash(),b.snapshotHash());
    }
    @Test void pacingAndRecordedReplayProduceSameOfficialCareerResult() throws Exception {
        var world=WorldGenerator.generate(71,PrototypeRulesJson.bundled());var f=TournamentPlanner.regular(1,world,71).nextFixture().orElseThrow();
        var p=ManagerMatchAdapter.prepare(world,f,Optional.empty(),shortInputs(),0);
        var slow=new MatchSession(p.inputs(),f.seed());finish(slow,1);var result=ManagerMatchAdapter.complete(p,slow);
        var fast=new MatchSession(p.inputs(),f.seed());finish(fast,10000);assertEquals(result,ManagerMatchAdapter.complete(p,fast));
        var replay=MatchSession.replay(p.inputs(),result.replayJson());finish(replay,17);
        assertEquals(result.eventHash(),replay.engine().state().eventStream().contentHash());
        assertEquals(10,result.players().size());
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.complete(p,new MatchSession(p.inputs(),f.seed()+1)));
    }
}
