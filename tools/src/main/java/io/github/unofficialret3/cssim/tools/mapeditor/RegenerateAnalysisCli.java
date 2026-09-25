package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalyzer;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Regenerates every map's stamped {@link MapAnalysis} file (roadmap gate 2, §2.10) —
 * the same computation the map editor's Analysis view runs live, run here in batch
 * for CI/content-freeze convenience via the {@code tools} module's {@code
 * regenerateMapAnalysis} Gradle task.
 */
public final class RegenerateAnalysisCli {

    private RegenerateAnalysisCli() {
    }

    /**
     * Regenerates every {@code *.json} map file in {@code args[0]} into a stamped
     * analysis file in {@code args[1]}. Each output file is named after the source
     * map file's basename (e.g. {@code Map1.json} → {@code Map1.analysis.json}),
     * not the map's internal {@code mapId} field, which may differ from the file
     * name for existing maps.
     *
     * @param args {@code [mapsDirectory, outputAnalysisDirectory]}
     * @throws IllegalArgumentException if {@code args} doesn't have exactly two elements
     * @throws UncheckedIOException     if a map file can't be read, the output
     *                                  directory can't be created, or an analysis
     *                                  file can't be written
     */
    public static void main(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: RegenerateAnalysisCli <mapsDir> <outputAnalysisDir>");
        }
        Path mapsDir = Path.of(args[0]);
        Path outputDir = Path.of(args[1]);
        try {
            Files.createDirectories(outputDir);
            try (Stream<Path> files = Files.list(mapsDir)) {
                for (Path mapFile : files.filter(p -> p.toString().endsWith(".json")).sorted(Comparator.naturalOrder()).toList()) {
                    String json = Files.readString(mapFile);
                    GridMap map = GridMapLoader.load(json);
                    MapAnalysis analysis = MapAnalyzer.analyze(map);
                    String baseName = mapFile.getFileName().toString().replaceAll("\\.json$", "");
                    Path outputFile = outputDir.resolve(baseName + ".analysis.json");
                    MapAnalysisJson.writeStamped(analysis, MapAnalysisJson.sha256(mapFile), outputFile);
                    System.out.println("Wrote " + outputFile);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
