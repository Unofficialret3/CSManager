package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TemplatePoolAssemblerTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));

    @Test
    void assemblesAtLeastOneTAndOneCtPlanForEveryRealMap() throws IOException {
        Path templatesDir = DATA_DIR.resolve("tactics/templates");
        for (String mapName : List.of("Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7")) {
            Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
            Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
            MapAnalysis analysis = MapAnalysisJson.loadStamped(analysisFile, mapFile);

            List<GameplanPlan> plans = TemplatePoolAssembler.instantiateAll(analysis, new MapId(mapName), "gate2-v1", templatesDir);

            assertTrue(plans.stream().anyMatch(p -> p.side() == Side.T), mapName + ": no T plan assembled");
            assertTrue(plans.stream().anyMatch(p -> p.side() == Side.CT), mapName + ": no CT plan assembled");
            assertTrue(plans.stream().anyMatch(p -> p.id().equals("t-default")), mapName + ": Default missing");
            // No duplicate plan ids within one map's assembled pool.
            assertEquals(plans.size(), plans.stream().map(GameplanPlan::id).distinct().count());
        }
    }
}
