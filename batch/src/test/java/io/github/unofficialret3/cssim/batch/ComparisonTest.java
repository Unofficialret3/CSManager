package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** CRN pairing, relabeling and export contracts are checked independently of balance targets. */
class ComparisonTest {
    /** Same inputs must give zero paired differences and serial/parallel byte equality. */
    @Test void identicalVariantsAndSchedulingPreservePairs() {
        var scenario = BatchRunnerTest.scenario();
        var serial = BatchRunner.compare(scenario,scenario,10,42,false);
        var parallel = BatchRunner.compare(scenario,scenario,10,42,true);
        assertEquals(serial,parallel);
        assertEquals(serial.baseline(),serial.variant());
        assertEquals(0,serial.winRateChange());
        assertEquals(10,serial.unchanged());
        assertEquals(ComparisonCsv.format(scenario,scenario,serial),ComparisonCsv.format(scenario,scenario,parallel));
        var variant = scenario.varying(Skill.AIM,75.5);
        var changed = BatchRunner.compare(scenario,variant,10,42,true);
        assertEquals(serial.baseline(),changed.baseline());
        for (int i=0;i<10;i++) assertEquals(42+i,changed.variant().rounds().get(i).seed());
        assertEquals(changed,BatchRunner.compare(scenario,variant,10,42,false));
    }

    /** Relabeling unequal rosters must preserve physical outcomes for each seed. */
    @Test void teamLabelsDoNotChangeSideTactics() {
        var a = BatchRunnerTest.scenario().varying(Skill.AIM,75.5);
        var swapped = new Scenario(a.b(),a.a(),a.map(),a.weapons(),a.weaponId(),Side.CT);
        var before = BatchRunner.run(a,100,42,false);
        var after = BatchRunner.run(swapped,100,42,true);
        for (int i=0;i<100;i++) {
            var x = before.rounds().get(i); var y = after.rounds().get(i);
            assertEquals(x.winner(),y.winner());
            assertEquals(x.reason(),y.reason());
            assertEquals(x.ticks(),y.ticks());
            assertEquals(x.planted(),y.planted());
            for (int slot=0;slot<10;slot++) {
                var p = x.players().get(slot); var q = y.players().get((slot+5)%10);
                assertEquals(p.kills(),q.kills());
                assertEquals(p.damage(),q.damage());
                assertEquals(p.deaths(),q.deaths());
            }
        }
    }

    /** Known paired outcomes check signs/counts and reject mismatched seed schedules. */
    @Test void countsGainsAndLossesAndRejectsMisalignment() {
        var base = Statistics.summarize(List.of(sample(0,42,false),sample(1,43,true),sample(2,44,false)));
        var variant = Statistics.summarize(List.of(sample(0,42,true),sample(1,43,false),sample(2,44,true)));
        var result = new ComparisonReport(base,variant);
        assertEquals(2,result.gainedWins()); assertEquals(1,result.lostWins());
        assertEquals(0,result.unchanged()); assertEquals(1.0/3,result.winRateChange());
        assertThrows(IllegalArgumentException.class,()->new ComparisonReport(base,Statistics.summarize(List.of(sample(0,9,true)))));
        var wrongSeeds = Statistics.summarize(List.of(sample(0,41,true),sample(1,43,false),sample(2,44,true)));
        assertThrows(IllegalArgumentException.class,()->new ComparisonReport(base,wrongSeeds));
    }

    /** CLI compares a real alternate roster and exports one row for each shared seed. */
    @Test void cliExportsPairedCsv(@TempDir Path directory) throws Exception {
        Path roster = directory.resolve("variant.json"), csv = directory.resolve("paired.csv");
        try (var input = Inputs.class.getResourceAsStream("/rosters/team_a.json")) {
            Files.writeString(roster,new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).replace("\"aim\": 50","\"aim\": 75.5"));
        }
        var bytes = new java.io.ByteArrayOutputStream(); var out = new java.io.PrintStream(bytes);
        assertEquals(0,Main.execute(new String[]{"--compare-a",roster.toString(),"--n","2","--out",csv.toString()},out,out));
        assertEquals(3,Files.readAllLines(csv).size());
        assertTrue(bytes.toString().contains("2 shared seeds, 4 total rounds"));
        assertEquals(2,Main.execute(new String[]{"--compare-a",roster.toString(),"--sweep","AIM"},out,out));
    }

    private static RoundSample sample(int index,long seed,boolean aWin) {
        var players = java.util.stream.IntStream.range(0,10).mapToObj(i -> new PlayerRound(i+1,i<5?"A":"B","p"+i,
                i<5?Side.T:Side.CT,0,0,0,0,true,false,0,0)).toList();
        return new RoundSample(index,seed,Side.T,aWin?Side.T:Side.CT,io.github.unofficialret3.cssim.engine.core.RoundEndReason.TIME_EXPIRED,1,false,"test",players);
    }
}
