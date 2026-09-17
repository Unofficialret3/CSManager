package io.github.unofficialret3.cssim.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.unofficialret3.cssim.engine.core.Side;
import java.io.IOException;
import java.io.PrintStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** D6 neutral event export: raw facts only, and identical results to the parallel batch. */
class EventExportTest {

    @Test
    void utilityExportsRawFactsInOriginalEventOrder(@TempDir Path directory) throws IOException {
        var scenario = scenario();
        var stream = new io.github.unofficialret3.cssim.engine.core.EventStream();
        var a = new io.github.unofficialret3.cssim.engine.core.PlayerId(1);
        var b = new io.github.unofficialret3.cssim.engine.core.PlayerId(6);
        stream.add(new io.github.unofficialret3.cssim.engine.core.UtilityThrown(0, a,
                io.github.unofficialret3.cssim.engine.core.UtilityKind.FLASH,
                new io.github.unofficialret3.cssim.engine.map.GridPosition(3, 4)));
        stream.add(new io.github.unofficialret3.cssim.engine.core.Damage(1, a, b, 10,
                scenario.weapons().require(scenario.weaponId())));
        stream.add(new io.github.unofficialret3.cssim.engine.core.PlayerBlinded(1, a, b, 20, 10));
        stream.add(new io.github.unofficialret3.cssim.engine.core.UtilityActive(2,
                io.github.unofficialret3.cssim.engine.core.UtilityKind.SMOKE, null, 180));
        stream.add(new io.github.unofficialret3.cssim.engine.core.RoundEnded(3,
                new io.github.unofficialret3.cssim.engine.core.RoundOutcome(Side.CT,
                        io.github.unofficialret3.cssim.engine.core.RoundEndReason.TIME_EXPIRED)));
        try (var export = EventExport.open(directory, scenario, 42, 1)) {
            assertTrue(export.paths().contains(directory.resolve("utility.csv")));
            export.accept(0, 42, stream);
        }
        var utility = rows(directory.resolve("utility.csv"));
        assertEquals(3, utility.size());
        assertEquals("\"0\",\"0\",\"0.00000000\",\"0\",\"THROWN\",\"FLASH\",\"1\",\"\",\"3\",\"4\",\"\",\"\",\"\",\"\"", utility.get(0));
        assertEquals("\"0\",\"1\",\"0.10000000\",\"2\",\"BLINDED\",\"FLASH\",\"1\",\"6\",\"\",\"\",\"\",\"\",\"20\",\"10\"", utility.get(1));
        assertTrue(utility.get(2).endsWith(",\"\",\"180\",\"\",\"\""));
        assertTrue(rows(directory.resolve("damages.csv")).getFirst().endsWith(",\"1\""));
    }

    @Test
    void preservesCrossTableOrderAndDefuseTime(@TempDir Path directory) throws IOException {
        var scenario = scenario();
        var weapon = scenario.weapons().require(scenario.weaponId());
        var stream = new io.github.unofficialret3.cssim.engine.core.EventStream();
        var a = new io.github.unofficialret3.cssim.engine.core.PlayerId(1);
        var b = new io.github.unofficialret3.cssim.engine.core.PlayerId(6);
        stream.add(new io.github.unofficialret3.cssim.engine.core.Damage(7,a,b,40,weapon));
        stream.add(new io.github.unofficialret3.cssim.engine.core.Kill(7,a,b,weapon,false));
        stream.add(new io.github.unofficialret3.cssim.engine.core.Damage(7,b,a,20,weapon));
        stream.add(new io.github.unofficialret3.cssim.engine.core.RoundEnded(20,
                new io.github.unofficialret3.cssim.engine.core.RoundOutcome(Side.CT,
                        io.github.unofficialret3.cssim.engine.core.RoundEndReason.BOMB_DEFUSED)));
        try (var export = EventExport.open(directory,scenario,42,1)) { export.accept(0,42,stream); }
        assertTrue(rows(directory.resolve("damages.csv")).get(0).endsWith(",\"0\""));
        assertTrue(rows(directory.resolve("kills.csv")).getFirst().endsWith(",\"1\""));
        assertTrue(rows(directory.resolve("damages.csv")).get(1).endsWith(",\"2\""));
        assertEquals("\"2.00000000\"",rows(directory.resolve("rounds.csv")).getFirst().split(",")[11]);
    }

    @Test
    void invalidInputsDoNotTruncateExistingExport(@TempDir Path directory) throws IOException {
        Path rounds = directory.resolve("rounds.csv");
        Files.writeString(rounds,"keep");
        assertThrows(IllegalArgumentException.class,()->EventExport.open(directory,scenario(),42,0));
        assertThrows(IllegalArgumentException.class,()->EventExport.open(directory,scenario(),Long.MAX_VALUE,2));
        assertEquals("keep",Files.readString(rounds));
    }

    @Test
    void unsupportedFireRejectsTheRoundBeforeWritingFacts(@TempDir Path directory) throws IOException {
        var scenario = scenario();
        var stream = new io.github.unofficialret3.cssim.engine.core.EventStream();
        var a = new io.github.unofficialret3.cssim.engine.core.PlayerId(1);
        var b = new io.github.unofficialret3.cssim.engine.core.PlayerId(6);
        stream.add(new io.github.unofficialret3.cssim.engine.core.Damage(0, a, b, 1,
                scenario.weapons().require(scenario.weaponId())));
        stream.add(new io.github.unofficialret3.cssim.engine.core.FireDamage(1, a, b, 2));
        stream.add(new io.github.unofficialret3.cssim.engine.core.RoundEnded(2,
                new io.github.unofficialret3.cssim.engine.core.RoundOutcome(Side.CT,
                        io.github.unofficialret3.cssim.engine.core.RoundEndReason.TIME_EXPIRED)));
        try (var export = EventExport.open(directory, scenario, 42, 1)) {
            assertThrows(IllegalArgumentException.class, () -> export.accept(0, 42, stream));
        }
        assertTrue(rows(directory.resolve("damages.csv")).isEmpty());
        assertTrue(rows(directory.resolve("rounds.csv")).isEmpty());
    }

    @Test
    void reportCannotOverwriteNeutralTables(@TempDir Path directory) throws IOException {
        Path rounds = directory.resolve("rounds.csv"); Files.writeString(rounds,"keep");
        var out = new PrintStream(new ByteArrayOutputStream());
        assertEquals(2,Main.execute(new String[]{"--events-out",directory.toString(),"--out",rounds.toString(),"--n","1"},out,out));
        assertEquals("keep",Files.readString(rounds));
    }

    @Test
    void damagePrecisionDoesNotRoundAnAssistIntoExistence(@TempDir Path directory) throws IOException {
        var scenario = scenario();
        var stream = new io.github.unofficialret3.cssim.engine.core.EventStream();
        stream.add(new io.github.unofficialret3.cssim.engine.core.Damage(0,
                new io.github.unofficialret3.cssim.engine.core.PlayerId(1),
                new io.github.unofficialret3.cssim.engine.core.PlayerId(6),19.999999999,scenario.weapons().require(scenario.weaponId())));
        stream.add(new io.github.unofficialret3.cssim.engine.core.RoundEnded(1,
                new io.github.unofficialret3.cssim.engine.core.RoundOutcome(Side.CT,
                        io.github.unofficialret3.cssim.engine.core.RoundEndReason.TIME_EXPIRED)));
        try (var export = EventExport.open(directory,scenario,42,1)) { export.accept(0,42,stream); }
        assertEquals("\"19.999999999\"",rows(directory.resolve("damages.csv")).getFirst().split(",")[5]);
    }

    private static Scenario scenario() {
        return new Scenario(Inputs.roster("", true), Inputs.roster("", false), Inputs.map("arena_01"),
                Inputs.weapons(""), "ak_47", Side.T);
    }

    private static List<String> rows(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        return lines.subList(1, lines.size());
    }

    @Test
    void exportingDoesNotChangeTheReportTheParallelBatchProduces(@TempDir Path directory) throws IOException {
        Scenario scenario = scenario();
        BatchReport parallel = BatchRunner.run(scenario, 12, 42, true);
        BatchReport exported;
        try (var export = EventExport.open(directory, scenario, 42, 12)) {
            exported = BatchRunner.runWithEvents(scenario, 12, 42, export);
        }
        assertEquals(CsvReports.roundsCsv(scenario, parallel), CsvReports.roundsCsv(scenario, exported));
    }

    @Test
    void writesEveryTableWithItsHeaderAndOneRowPerRoundAndPlayerRound(@TempDir Path directory) throws IOException {
        Scenario scenario = scenario();
        try (var export = EventExport.open(directory, scenario, 42, 7)) {
            BatchRunner.runWithEvents(scenario, 7, 42, export);
        }
        for (Path file : List.of(directory.resolve("rounds.csv"), directory.resolve("kills.csv"),
                directory.resolve("damages.csv"), directory.resolve("players.csv"),
                directory.resolve("shots.csv"), directory.resolve("source.json"))) {
            assertTrue(Files.exists(file), "missing " + file.getFileName());
        }
        assertEquals(7, rows(directory.resolve("rounds.csv")).size());
        assertEquals(70, rows(directory.resolve("players.csv")).size());
    }

    @Test
    void killRowsMatchTheReportsKillCounts(@TempDir Path directory) throws IOException {
        Scenario scenario = scenario();
        BatchReport report;
        try (var export = EventExport.open(directory, scenario, 42, 9)) {
            report = BatchRunner.runWithEvents(scenario, 9, 42, export);
        }
        int kills = 0;
        for (RoundSample round : report.rounds()) {
            for (PlayerRound player : round.players()) kills += player.kills();
        }
        assertEquals(kills, rows(directory.resolve("kills.csv")).size());
    }

    @Test
    void shotsTableIsHeaderOnlyBecauseTheEngineEmitsNoShotEvents(@TempDir Path directory) throws IOException {
        Scenario scenario = scenario();
        try (var export = EventExport.open(directory, scenario, 42, 3)) {
            BatchRunner.runWithEvents(scenario, 3, 42, export);
        }
        List<String> lines = Files.readAllLines(directory.resolve("shots.csv"), StandardCharsets.UTF_8);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).startsWith("round_id,"));
    }

    @Test
    void unmodelledColumnsStayEmptyAndModelledFalsehoodsStayFalse(@TempDir Path directory) throws IOException {
        Scenario scenario = scenario();
        try (var export = EventExport.open(directory, scenario, 42, 5)) {
            BatchRunner.runWithEvents(scenario, 5, 42, export);
        }
        for (String row : rows(directory.resolve("damages.csv"))) {
            String[] cells = row.split(",");
            assertEquals("\"\"", cells[6], "amount_armor must be empty, not zero");
            assertEquals("\"false\"", cells[8], "is_utility is a modelled falsehood, not missing data");
            assertEquals("\"\"", cells[9], "hitgroup is not modelled");
        }
        for (String row : rows(directory.resolve("kills.csv"))) {
            String[] cells = row.split(",");
            assertEquals("\"\"", cells[8], "headshot must be empty: DuelModel never rolls a hit region");
            assertEquals("\"\"", cells[9], "distance is not carried by Kill events");
        }
        for (String row : rows(directory.resolve("players.csv"))) {
            String[] cells = row.split(",");
            assertEquals("\"\"", cells[5], "equipment_value is unknown before an economy");
            assertEquals("\"false\"", cells[6], "has_armor is modelled and false");
            assertEquals("\"\"", cells[7], "has_helmet is not modelled at all");
        }
    }

    @Test
    void exportRejectsCombinationsThatWouldCollideRoundIds() {
        var out = new PrintStream(new ByteArrayOutputStream());
        var errors = new ByteArrayOutputStream();
        assertEquals(2, Main.execute(new String[] {"--events-out", "x", "--sweep", "AIM"}, out, new PrintStream(errors)));
        assertTrue(errors.toString(StandardCharsets.UTF_8).contains("--events-out"));
        var parallelErrors = new ByteArrayOutputStream();
        assertEquals(2, Main.execute(new String[] {"--events-out", "x", "--parallel"}, out, new PrintStream(parallelErrors)));
        assertTrue(parallelErrors.toString(StandardCharsets.UTF_8).contains("serially"));
    }

    @Test
    void anUnfinishedRoundCannotBeExported(@TempDir Path directory) throws IOException {
        Scenario scenario = scenario();
        try (var export = EventExport.open(directory, scenario, 42, 1)) {
            assertThrows(IllegalArgumentException.class,
                    () -> export.accept(0, 42, new io.github.unofficialret3.cssim.engine.core.EventStream()));
        }
    }
}
