package io.github.unofficialret3.cssim.tools.mapeditor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RegenerateAnalysisCliTest {

    @Test
    void regeneratesAStampedAnalysisFileForEveryMapJsonInTheDirectory(@TempDir Path tempDir) throws IOException {
        Path mapsDir = tempDir.resolve("maps");
        Path analysisDir = tempDir.resolve("analysis");
        Files.createDirectories(mapsDir);

        // Four cells in a row: T_SPAWN, A_SITE, CT_SPAWN, B_SITE. MapAnalyzer.analyze
        // computes a TravelTimeComputer field from all four of T_SPAWN/CT_SPAWN/A_SITE/
        // B_SITE (not just the two spawns), and TravelTimeComputer.compute throws
        // IllegalArgumentException if its zone has no walkable cells on the map - so all
        // four zones need at least one walkable cell for analyze() to succeed here.
        String mapJson = """
                {"mapId":"cli-test","cellSize":32,"width":4,"height":1,
                 "legend":{".":{"walkable":true,"blocksSight":false}},
                 "cells":["...."],
                 "zoneLegend":{"T":"T_SPAWN","A":"A_SITE","X":"CT_SPAWN","B":"B_SITE"},
                 "zones":["TAXB"]}
                """;
        Files.writeString(mapsDir.resolve("cli-test.json"), mapJson);

        RegenerateAnalysisCli.main(new String[]{mapsDir.toString(), analysisDir.toString()});

        Path analysisFile = analysisDir.resolve("cli-test.analysis.json");
        assertTrue(Files.exists(analysisFile));
        // Re-loading through the stamped loader must succeed against the same map file.
        var loaded = io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson.loadStamped(
                analysisFile, mapsDir.resolve("cli-test.json"));
        assertEquals("cli-test", loaded.mapId().value());
    }
}
