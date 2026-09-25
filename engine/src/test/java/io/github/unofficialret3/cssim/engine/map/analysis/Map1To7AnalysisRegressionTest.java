package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Regression coverage against the real, committed Map1-Map7 content and their
 *  stamped analyses (roadmap gate 2, §9 build order step 1's final check) - the
 *  small synthetic maps in Tasks 2-8's own tests exercise each algorithm in
 *  isolation; this exercises the whole pipeline at real map scale (~2.5k-4k
 *  walkable cells) and against real zone-naming diversity across all seven maps. */
class Map1To7AnalysisRegressionTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));

    @ParameterizedTest
    @ValueSource(strings = {"Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7"})
    void realMapAnalysisIsDeterministicAndMatchesItsStampedFile(String mapName) throws IOException {
        Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
        Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
        GridMap map = GridMapLoader.load(Files.readString(mapFile));

        MapAnalysis first = MapAnalyzer.analyze(map);
        MapAnalysis second = MapAnalyzer.analyze(map);
        assertEquals(first.tEntries(), second.tEntries(), mapName + ": tEntries not deterministic");
        assertEquals(first.ctEntries(), second.ctEntries(), mapName + ": ctEntries not deterministic");
        assertEquals(first.eligibility(), second.eligibility(), mapName + ": eligibility not deterministic");
        assertEquals(first.controlPoint(), second.controlPoint(), mapName + ": controlPoint not deterministic");

        MapAnalysis stamped = MapAnalysisJson.loadStamped(analysisFile, mapFile);
        assertEquals(first.eligibility(), stamped.eligibility(),
                mapName + ": committed analysis file is stale - rerun :tools:regenerateMapAnalysis");
        assertEquals(first.controlPoint(), stamped.controlPoint(),
                mapName + ": committed controlPoint is stale - rerun :tools:regenerateMapAnalysis");
    }
}
