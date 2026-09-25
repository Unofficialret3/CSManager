package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MapAnalyzerTest {

    private static GridMap simpleTwoSiteMap() {
        // 5x3: T_SPAWN(0,1) - MID(1,1)/(2,1)/(3,1) - CT_SPAWN(4,1); A_SITE(2,0);
        // B_SITE(2,2). Mirrors ControlPointComputerTest's hub map.
        Cell[][] cells = new Cell[3][5];
        for (Cell[] row : cells) for (int x = 0; x < 5; x++) row[x] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][1] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        return GridMapLoader.loadForTesting(new MapId("analyzer-test"), 32, 5, 3, cells);
    }

    @Test
    void analyzeProducesAConsistentAnalysis() {
        GridMap map = simpleTwoSiteMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);

        assertEquals(map.mapId(), analysis.mapId());
        assertEquals(MapAnalyzer.ANALYZER_VERSION, analysis.analyzerVersion());
        assertEquals(java.util.Optional.of(new ZoneId("MID")), analysis.controlPoint());
        assertFalse(analysis.tEntries().isEmpty());
        assertFalse(analysis.ctEntries().isEmpty());
        assertTrue(analysis.eligibility().stream().anyMatch(e -> e.templateId().equals("ct-heavy-mid") && e.eligible()));
    }

    @Test
    void analyzeIsDeterministicAcrossRepeatedRuns() {
        GridMap map = simpleTwoSiteMap();
        MapAnalysis first = MapAnalyzer.analyze(map);
        MapAnalysis second = MapAnalyzer.analyze(map);
        assertEquals(first.tEntries(), second.tEntries());
        assertEquals(first.ctEntries(), second.ctEntries());
        assertEquals(first.controlPoint(), second.controlPoint());
        assertEquals(first.contactPoints(), second.contactPoints());
        assertEquals(first.eligibility(), second.eligibility());
    }
}
