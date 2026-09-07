package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;
import java.util.concurrent.CancellationException;
import static org.junit.jupiter.api.Assertions.*;

/** Small end-to-end batches only: no invocation exceeds ten rounds. */
class BatchRunnerTest {
    /** Internal fixture shared with input and statistics tests. */
    static Scenario scenario() {
        return new Scenario(Inputs.roster("",true),Inputs.roster("",false),Inputs.map("arena_01"),Inputs.weapons(""),"ak_47",Side.T);
    }

    /** Scheduling must not change events, row order, sums or canonical CSV bytes. */
    @Test void serialAndParallelAreIdenticalForTenRounds() {
        var scenario = scenario();
        var serial = BatchRunner.run(scenario,10,42,false);
        var parallel = BatchRunner.run(scenario,10,42,true);
        assertEquals(serial,parallel);
        assertEquals(CsvReports.roundsCsv(scenario,serial),CsvReports.roundsCsv(scenario,parallel));
        for (int i=0;i<10;i++) {
            assertEquals(42+i,serial.rounds().get(i).seed());
            assertEquals(i,serial.rounds().get(i).index());
            double totalDamage = serial.rounds().get(i).players().stream().mapToDouble(PlayerRound::damage).sum();
            assertTrue(totalDamage >= 0 && totalDamage <= 1000.000001);
        }
        assertEquals(10,serial.teams().get(0).wins()+serial.teams().get(1).wins());
    }

    /** Three points × two rounds = six total rounds, with original inputs untouched. */
    @Test void sweepChangesOnlyOneSkillAndReusesSeeds() {
        var scenario = scenario();
        var varied = scenario.varying(Skill.AIM,90);
        assertEquals(scenario.b(),varied.b());
        assertEquals(50,scenario.a().players().getFirst().attributes().aim());
        assertEquals(90,varied.a().players().getFirst().attributes().aim());
        assertEquals(scenario.a().players().getFirst().attributes().rifling(),varied.a().players().getFirst().attributes().rifling());
        assertNotEquals(scenario.fingerprint(),varied.fingerprint());
        var points = BatchRunner.sweep(scenario,Skill.AIM,50,60,5,2,7,true,ignored -> {},() -> false);
        assertEquals(3,points.size());
        for (var point : points) {
            assertEquals(7,point.report().rounds().get(0).seed());
            assertEquals(8,point.report().rounds().get(1).seed());
        }
    }

    /** Decimal endpoints and short final steps survive through simulation without rounding to integers. */
    @Test void supportsFractionalSweeps() {
        assertEquals(java.util.List.of(0.01,0.02,0.03),BatchRunner.sweepValues(0.01,0.03,0.01));
        assertEquals(java.util.List.of(99.0,99.7,99.9),BatchRunner.sweepValues(99,99.9,0.7));
        assertThrows(IllegalArgumentException.class,()->BatchRunner.sweepValues(0,100,0.00001));
        assertThrows(IllegalArgumentException.class,()->BatchRunner.sweepValues(Double.NaN,100,1));
        var points = BatchRunner.sweep(scenario(),Skill.AIM,0.01,0.03,0.01,1,42,false,ignored->{},()->false);
        assertEquals(0.01,points.getFirst().value());
        assertEquals(0.03,points.getLast().value());
        assertEquals(99.9,scenario().varying(Skill.REACTION,99.9).a().players().getFirst().attributes().reaction());
    }

    /** Validation and pre-start cancellation must not begin simulation. */
    @Test void rejectsInvalidBatchAndSweepRequests() {
        var scenario = scenario();
        assertThrows(IllegalArgumentException.class,() -> BatchRunner.run(scenario,0,42,false));
        assertThrows(IllegalArgumentException.class,() -> BatchRunner.run(scenario,2,Long.MAX_VALUE,false));
        assertThrows(IllegalArgumentException.class,() -> BatchRunner.sweep(scenario,Skill.AIM,50,59,0,1,42,false,ignored->{},()->false));
        assertThrows(CancellationException.class,() -> BatchRunner.run(scenario,1,42,false,ignored->{},()->true));
    }
}
