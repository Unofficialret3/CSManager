package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class MapAnalysisJsonTest {

    private static GridMap simpleMap() {
        // 7x5: T_SPAWN(0,1) - MID(1,1)/(2,1)/(3,1) - CT_SPAWN(4,1); A_SITE(2,0); B_SITE(2,2);
        // ISOLATED(5,4) surrounded on all sides by walls — truly disconnected from spawns
        // to exercise the Infinity→null→Infinity codec path.
        Cell[][] cells = new Cell[5][7];
        for (Cell[] row : cells) for (int x = 0; x < 7; x++) row[x] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][1] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        cells[4][5] = new Cell(true, false, new ZoneId("ISOLATED"), false); // Walkable but isolated by walls
        return GridMapLoader.loadForTesting(new MapId("json-test"), 32, 7, 5, cells);
    }

    @Test
    void writeThenLoadRoundTripsTheAnalysis(@TempDir Path dir) throws IOException {
        GridMap map = simpleMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);
        Path mapFile = dir.resolve("json-test.json");
        Files.writeString(mapFile, "irrelevant content for hashing");
        Path analysisFile = dir.resolve("json-test.analysis.json");

        MapAnalysisJson.writeStamped(analysis, MapAnalysisJson.sha256(mapFile), analysisFile);
        MapAnalysis loaded = MapAnalysisJson.loadStamped(analysisFile, mapFile);

        assertEquals(analysis.mapId(), loaded.mapId());
        assertEquals(analysis.analyzerVersion(), loaded.analyzerVersion());
        assertEquals(analysis.controlPoint(), loaded.controlPoint());
        assertEquals(analysis.tEntries(), loaded.tEntries());
        assertEquals(analysis.ctEntries(), loaded.ctEntries());
        assertEquals(analysis.contactPoints(), loaded.contactPoints());
        assertEquals(analysis.eligibility(), loaded.eligibility());
        // Assert travel time fields (TravelTimeField wraps double[][] which requires deep comparison)
        assertEquals(analysis.tTravelTime().width(), loaded.tTravelTime().width());
        assertEquals(analysis.tTravelTime().height(), loaded.tTravelTime().height());
        assertTrue(Arrays.deepEquals(analysis.tTravelTime().ticks(), loaded.tTravelTime().ticks()));
        assertEquals(analysis.ctTravelTime().width(), loaded.ctTravelTime().width());
        assertEquals(analysis.ctTravelTime().height(), loaded.ctTravelTime().height());
        assertTrue(Arrays.deepEquals(analysis.ctTravelTime().ticks(), loaded.ctTravelTime().ticks()));
        // Assert rotation path cells
        assertEquals(analysis.ctRotationPathCells(), loaded.ctRotationPathCells());
    }

    @Test
    void loadingAfterTheMapFileChangesFailsLoudly(@TempDir Path dir) throws IOException {
        GridMap map = simpleMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);
        Path mapFile = dir.resolve("json-test.json");
        Files.writeString(mapFile, "original content");
        Path analysisFile = dir.resolve("json-test.analysis.json");
        MapAnalysisJson.writeStamped(analysis, MapAnalysisJson.sha256(mapFile), analysisFile);

        Files.writeString(mapFile, "edited content"); // map changed, analysis not regenerated

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> MapAnalysisJson.loadStamped(analysisFile, mapFile));
        assertTrue(error.getMessage().contains("hash"));
    }

    @Test
    void loadingAStaleAnalyzerVersionFailsLoudly(@TempDir Path dir) throws IOException {
        GridMap map = simpleMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);
        Path mapFile = dir.resolve("json-test.json");
        Files.writeString(mapFile, "content");
        Path analysisFile = dir.resolve("json-test.analysis.json");
        String hash = MapAnalysisJson.sha256(mapFile);
        // A stamped analysis carrying a made-up future version simulates the
        // analyzer having changed since this file was generated.
        MapAnalysis fromFutureVersion = new MapAnalysis(analysis.mapId(), MapAnalyzer.ANALYZER_VERSION + 1,
                analysis.tTravelTime(), analysis.ctTravelTime(), analysis.tEntries(), analysis.ctEntries(),
                analysis.controlPoint(), analysis.ctRotationPathCells(), analysis.contactPoints(), analysis.eligibility());
        MapAnalysisJson.writeStamped(fromFutureVersion, hash, analysisFile);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> MapAnalysisJson.loadStamped(analysisFile, mapFile));
        assertTrue(error.getMessage().contains("version"));
    }

    @Test
    void sha256IsStableForIdenticalContent(@TempDir Path dir) throws IOException {
        Path a = dir.resolve("a.txt");
        Path b = dir.resolve("b.txt");
        Files.writeString(a, "same content");
        Files.writeString(b, "same content");
        assertEquals(MapAnalysisJson.sha256(a), MapAnalysisJson.sha256(b));
    }
}
