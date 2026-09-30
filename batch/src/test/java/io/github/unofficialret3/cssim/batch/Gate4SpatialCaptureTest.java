package io.github.unofficialret3.cssim.batch;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Regression checks that Gate 4 spatial observation cannot change match decisions. */
final class Gate4SpatialCaptureTest {
    @Test
    void cliCapturesForcedActiveBo1(@org.junit.jupiter.api.io.TempDir Path directory) throws Exception {
        Path output = directory.resolve("map4.jsonl.gz");
        Gate4SpatialCapture.main(new String[]{output.toString(), "4204100000", "", "1", "Map4"});
        try (var reader = new java.io.BufferedReader(new InputStreamReader(
                new GZIPInputStream(Files.newInputStream(output)), StandardCharsets.UTF_8))) {
            assertTrue(reader.readLine().contains("\"mapId\":\"Map4\""));
            boolean observedZoneObjective = false;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("\"action\":\"Hold\"") && line.contains("\"actionZone\":\"")) {
                    observedZoneObjective = true;
                    break;
                }
            }
            assertTrue(observedZoneObjective, "A held site must identify the selected action zone");
        }
    }

    @Test
    void captureLeavesEventsAndReplayIdenticalToUnobservedActiveSeries() throws Exception {
        var inputs = MatchInputs.load("", 3);
        long seed = 4204000000L;
        var baseline = new MatchSession(inputs, seed);
        while (!baseline.engine().isFinished()) baseline.advance(2000, true);
        String events = baseline.engine().state().eventStream().contentHash();
        String replay = baseline.saveReplay();
        String statistics = MatchEvidence.statistics(baseline);

        var observed = new MatchSession(inputs, seed);
        Path output = Files.createTempFile("gate4-spatial-", ".jsonl.gz");
        try {
            try (var writer = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(output)), StandardCharsets.UTF_8))) {
                Gate4SpatialCapture.capture(observed, writer);
            }
            assertEquals(events, observed.engine().state().eventStream().contentHash());
            assertEquals(replay, observed.saveReplay());
            assertEquals(statistics, MatchEvidence.statistics(observed));
            int rounds = 0, players = 0;
            try (var reader = new java.io.BufferedReader(new InputStreamReader(
                    new GZIPInputStream(Files.newInputStream(output)), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.contains("\"kind\":\"round\"")) rounds++;
                    if (line.contains("\"kind\":\"player\"")) {
                        players++;
                        assertFalse(line.contains("\"routeQueries\":5"));
                    }
                }
            }
            assertTrue(rounds > 20);
            assertTrue(players > 1000);
        } finally {
            Files.deleteIfExists(output);
        }
    }
}
