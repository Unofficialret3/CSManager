package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.season.SeasonRunner;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Acceptance of actual pure calculators over ten career years; no official results are fabricated. */
class DevelopmentLongRunTest {
    @TempDir Path output;

    @Test void repeatsCanonicalBytesAndKeepsEveryWeeklyValueFiniteAndBounded() throws Exception {
        var rules=DevelopmentRulesJson.bundled();
        for(long seed:new long[]{7,42,99}) {
            var run=DevelopmentRunner.run(seed,520,rules);
            assertEquals(run.canonicalJson(),DevelopmentRunner.run(seed,520,rules).canonicalJson());
            assertNotNull(JsonParser.parse(run.canonicalJson()));
            assertEquals(rules.contentHash(),run.rulesHash());
            for(var trajectory:run.trajectories()) {
                assertEquals(520,trajectory.samples().size());
                for(var sample:trajectory.samples()) {
                    assertEquals(trajectory.initial().age()+(sample.week()-1)/52,sample.ageBefore());
                    assertEquals(trajectory.initial().age()+sample.week()/52,sample.ageAfter());
                    for(double value:sample.attributes()) assertTrue(Double.isFinite(value)&&value>=0&&value<=100);
                    for(double value:sample.mapKnowledge()) assertTrue(Double.isFinite(value)&&value>=0&&value<=100);
                    for(double value:sample.disposition()) assertTrue(Double.isFinite(value)&&Math.abs(value)<=1);
                    assertTrue(Double.isFinite(sample.load())&&sample.load()>=0&&sample.load()<=100);
                    assertTrue(Double.isFinite(sample.morale())&&sample.morale()>=0&&sample.morale()<=100);
                }
            }
            assertThrows(UnsupportedOperationException.class,()->run.trajectories().clear());
        }
    }

    @Test void exposesSoftTargetOvershootPhysicalDeclineAndRealZeroProgress() throws Exception {
        var run=DevelopmentRunner.run(42,520,DevelopmentRulesJson.bundled());
        var soft=profile(run,"soft-target");var cap=profile(run,"hard-cap-comparison");
        double target=soft.targets().getFirst();
        assertTrue(soft.samples().stream().anyMatch(s->s.attributes().getFirst()>target));
        assertTrue(cap.samples().stream().allMatch(s->s.attributes().getFirst()<=target));
        assertTrue(soft.samples().stream().anyMatch(DevelopmentRunner.Sample::attributeZeroProgress));
        assertTrue(soft.samples().stream().anyMatch(DevelopmentRunner.Sample::dispositionZeroProgress));
        var older=profile(run,"old-age-decline");
        assertTrue(older.samples().getLast().attributes().getFirst()<older.samples().getFirst().attributes().getFirst());
        for(var sample:older.samples()) {
            assertTrue(sample.changes().getFirst().decline()>0);
            assertEquals(0,sample.changes().get(4).decline());
        }
    }

    @Test void controlledPairsShareIdentityAndQuantilesButRespondToInputs() throws Exception {
        var run=DevelopmentRunner.run(7,520,DevelopmentRulesJson.bundled());
        var none=profile(run,"practice-0");var one=profile(run,"practice-1");var three=profile(run,"practice-3");
        assertEquals(none.initial(),one.initial());assertEquals(one.initial(),three.initial());
        assertEquals(0,none.samples().getFirst().changes().get(4).practice());
        assertTrue(one.samples().stream().mapToDouble(s->s.changes().get(4).practice()).sum()>0);
        assertTrue(three.samples().getLast().attributes().get(4)>one.samples().getLast().attributes().get(4));
        assertTrue(none.samples().getLast().attributes().getFirst()>profile(run,"untrained").samples().getLast().attributes().getFirst());
        assertTrue(profile(run,"personality-high").samples().getLast().attributes().getFirst()>profile(run,"personality-low").samples().getLast().attributes().getFirst());
        assertTrue(profile(run,"coach-boost").samples().getLast().attributes().getFirst()>none.samples().getLast().attributes().getFirst());
        assertEquals(none.initial().id(),profile(run,"coach-boost").initial().id());
        assertTrue(none.samples().getLast().mapKnowledge().getFirst()>none.samples().getFirst().mapKnowledge().getFirst());
    }

    @Test void cliWritesFreshEvidenceAndRejectsInvalidOrExistingOutput() throws Exception {
        Path directory=output.resolve("run");
        DevelopmentRunner.main(new String[]{"--seeds","7,42,99","--weeks","2","--out",directory.toString()});
        assertTrue(Files.readString(directory.resolve("seed-42.json")).contains("harness-only"));
        String original=Files.readString(directory.resolve("seed-42.json"));
        assertThrows(java.io.IOException.class,()->DevelopmentRunner.main(new String[]{"--out",directory.toString()}));
        assertEquals(original,Files.readString(directory.resolve("seed-42.json")));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRunner.run(42,0,DevelopmentRulesJson.bundled()));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRunner.main(new String[]{"--seeds","7,7","--out",output.resolve("duplicate").toString()}));
        assertFalse(Files.exists(output.resolve("duplicate")));
    }

    @Test void retainedBoundaryReplaysVerifyActualFrozenSnapshotsAndRejectChangedFiles() throws Exception {
        var inputs=MatchInputs.load("diagnostic",3);var setup=inputs.setup();
        var shortInputs=inputs.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(3,1,1,120,500_000)));
        var report=SeasonRunner.run(42,PrototypeRulesJson.bundled(),shortInputs);
        Path directory=output.resolve("season");report.write(directory);
        assertEquals(List.of("season-1-week-1-qf-1","season-1-week-4-final"),SeasonRunner.verifyBoundaryReplays(report,directory));
        assertEquals(List.of(1,2,3,4),report.state().development().completedWeeks());
        assertEquals(52,report.state().world().players().size());
        var first=directory.resolve("series/season-1-week-1-qf-1/replay.json");Files.writeString(first,"{}");
        assertThrows(IllegalArgumentException.class,()->SeasonRunner.verifyBoundaryReplays(report,directory));
    }

    /** Internal lookup keeps expectations independent of profile construction. */
    private static DevelopmentRunner.Trajectory profile(DevelopmentRunner.Run run,String name) {
        return run.trajectories().stream().filter(t->t.profile().equals(name)).findFirst().orElseThrow();
    }
}
