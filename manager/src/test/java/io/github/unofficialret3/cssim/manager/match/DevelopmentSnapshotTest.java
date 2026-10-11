package io.github.unofficialret3.cssim.manager.match;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.replay.FullMatchManifest;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentPlanner;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Integration evidence for the immutable career-to-engine development boundary. */
class DevelopmentSnapshotTest {
    // Shared immutable fixture avoids repeating genuine engine series for snapshot-only assertions.
    private static WorldState before;
    private static PreparedMatch oldMatch, newMatch;
    private static CompletedSeries oldResult;
    private static DevelopmentUpdate update;
    private static String oldManifest, oldDigest;

    // Internal lifecycle fixture freezes a real match before development; tests consume its immutable evidence.
    @BeforeAll static void settleOneWeekAfterPreparingAndPlayingAnOldSnapshot() throws Exception {
        var generated=WorldGenerator.generate(42,PrototypeRulesJson.bundled());
        // Deliberately unsorted slots expose accidental ID sorting at the engine boundary.
        before=new WorldState(generated.clubs().stream().map(c->new Club(c.id(),c.name(),
                List.of(c.activeRoster().get(3),c.activeRoster().get(1),c.activeRoster().get(4),c.activeRoster().get(0),c.activeRoster().get(2)),c.designatedIgl())).toList(),generated.players());
        var fixture=TournamentPlanner.regular(1,before,42).nextFixture().orElseThrow();
        var base=ManagerMatchAdapterTest.shortInputs();var setup=base.setup();
        base=base.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(1,1,1,120,500_000)));
        oldMatch=ManagerMatchAdapter.prepare(before,fixture,Optional.of(fixture.clubB().orElseThrow()),base,0);
        oldManifest=FullMatchManifest.write(oldMatch.inputs().setup());oldDigest=oldMatch.snapshotHash();
        var session=new MatchSession(oldMatch.inputs(),oldMatch.seed());
        ManagerMatchAdapterTest.finish(session,10000);oldResult=ManagerMatchAdapter.complete(oldMatch,session);
        var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var rules=DevelopmentRulesJson.bundled();
        var development=DevelopmentState.initial(before,42,maps,rules);
        var plan=new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.ATTRIBUTE,2),
                new TrainingAllocation(TrainingAllocation.Category.DISPOSITION,2),new TrainingAllocation(TrainingAllocation.Category.MAP_KNOWLEDGE,1)));
        var orders=before.clubs().stream().map(c->new WeeklyTrainingOrder(c.id(),1,plan,
                c.activeRoster().stream().flatMap(id->java.util.stream.Stream.<TrainingTarget>of(
                        new AttributeTarget(id,AttributeKey.AIM),
                        new DispositionTarget(id,Disposition.DispositionAxis.AGGRESSION,before.player(id).disposition().aggression()>0?-1:1),
                        new MapTarget(id,maps.getFirst()))).toList())).toList();
        update=DevelopmentService.closeWeek(before,development,orders,List.of(oldResult),1,42,rules,List.of());
        newMatch=ManagerMatchAdapter.prepare(update.world(),fixture,Optional.of(fixture.clubB().orElseThrow()),base,1);
    }

    @Test void newSnapshotsReadDevelopedValuesOnSevenMapsWithoutReorderingEitherRoster() {
        // Catches stale/default skills, a single-map refresh, or career-ID sorting replacing lineup slots.
        var roster=new ArrayList<>(before.club(oldMatch.clubA()).activeRoster());
        roster.addAll(before.club(oldMatch.clubB()).activeRoster());
        assertEquals(roster,new ArrayList<>(oldMatch.playerIds().values()));
        assertEquals(roster,new ArrayList<>(newMatch.playerIds().values()));
        assertEquals(new ArrayList<>(oldMatch.playerIds().keySet()),new ArrayList<>(newMatch.playerIds().keySet()));
        assertEquals(7,newMatch.inputs().setup().mapPool().size());
        assertTrue(roster.stream().anyMatch(id->before.player(id).attributes().aim()!=update.world().player(id).attributes().aim()));
        assertTrue(roster.stream().anyMatch(id->!before.player(id).disposition().equals(update.world().player(id).disposition())));
        assertNotEquals(oldDigest,newMatch.snapshotHash());
        for(int mapIndex=0;mapIndex<7;mapIndex++) {
            var oldMap=oldMatch.inputs().setup().mapPool().get(mapIndex);
            var newMap=newMatch.inputs().setup().mapPool().get(mapIndex);
            assertEquals(oldMap.map().mapId(),newMap.map().mapId());
            for(int slot=0;slot<10;slot++) {
                var id=roster.get(slot);var oldActor=oldMap.players().get(slot);var newActor=newMap.players().get(slot);
                assertEquals(before.player(id).attributes(),oldActor.attributes());
                assertEquals(before.player(id).disposition(),oldActor.disposition());
                assertEquals(update.world().player(id).attributes(),newActor.attributes());
                assertEquals(update.world().player(id).disposition(),newActor.disposition());
                assertEquals(oldActor.id(),newActor.id());assertEquals(id,newMatch.playerIds().get(newActor.id()));
                assertEquals(oldActor.spawn(),newActor.spawn());assertEquals(oldActor.side(),newActor.side());
                assertEquals(oldActor.isDesignatedIgl(),newActor.isDesignatedIgl());
            }
        }
        assertEquals(oldManifest,FullMatchManifest.write(oldMatch.inputs().setup()));
        assertEquals(oldDigest,ManagerMatchAdapter.snapshotHash(oldMatch.fixtureId(),oldMatch.seed(),oldMatch.clubA(),oldMatch.clubB(),oldMatch.playerIds(),oldMatch.inputs()));
    }

    @Test void oldReplayRetainsItsOriginalSetupAndEventHashAfterWeeklyDevelopment() {
        // Catches reconstruction from the current world instead of the recorded immutable match setup.
        var replay=MatchSession.replay(oldMatch.inputs(),oldResult.replayJson());
        assertEquals(oldManifest,FullMatchManifest.write(replay.inputs().setup()));
        ManagerMatchAdapterTest.finish(replay,17);
        assertFalse(replay.engine().isAborted());
        assertEquals(oldResult.eventHash(),replay.engine().state().eventStream().contentHash());
        assertEquals(oldDigest,oldMatch.snapshotHash());
        assertEquals(oldManifest,FullMatchManifest.write(oldMatch.inputs().setup()));
    }

    @Test void watchPacingWithAdditionalReportReadsAndInstantAcceptIdenticalInputsAndProduceIdenticalResults() {
        // Catches report reads affecting match RNG/decisions or consumer pacing changing accepted inputs.
        var watch=new MatchSession(newMatch.inputs(),newMatch.seed());
        int advances=0;
        while(!watch.engine().isFinished()) {
            var hash=watch.engine().state().eventStream().contentHash();
            readDevelopmentReport();
            assertEquals(hash,watch.engine().state().eventStream().contentHash());
            watch.advance(1,true);assertTrue(++advances<100_000);
        }
        var instant=new MatchSession(newMatch.inputs(),newMatch.seed());
        ManagerMatchAdapterTest.finish(instant,10000);
        var watched=ManagerMatchAdapter.complete(newMatch,watch);
        var simulated=ManagerMatchAdapter.complete(newMatch,instant);
        assertEquals(watched.eventHash(),simulated.eventHash());
        assertEquals(watched.replayJson(),simulated.replayJson());
        assertEquals(watched,simulated);
        assertSame(update.report(),update.development().reports().getFirst());
        assertEquals(oldManifest,FullMatchManifest.write(oldMatch.inputs().setup()));
        assertEquals(oldDigest,oldMatch.snapshotHash());
    }

    // Reads the actual weekly report projection; it must remain observational during live consumption.
    private static void readDevelopmentReport() {
        assertEquals(List.of(1),update.development().completedWeeks());
        assertEquals(update.report().inputDigest(),update.development().inputDigests().get(1));
        for(var row:update.development().reports().getFirst().players()) {
            assertEquals(update.world().player(row.player()),row.after());
            assertEquals(update.development().player(row.player()),row.developmentAfter());
            row.attributeZeroProgress();row.dispositionZeroProgress();
        }
    }
}
