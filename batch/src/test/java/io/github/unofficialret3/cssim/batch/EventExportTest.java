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
