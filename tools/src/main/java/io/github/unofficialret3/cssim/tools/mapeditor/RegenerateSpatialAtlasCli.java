package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasJson;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Regenerates every map's stamped {@link SpatialAtlas} file (roadmap §2.1-B) — run in
 * batch via the {@code tools} module's {@code regenerateSpatialAtlas} Gradle task,
 * the same convention {@link RegenerateAnalysisCli} already establishes for {@code
 * MapAnalysis}. Expensive by design (roadmap: offline generation, not per-match); this
 * is the only supported way to produce the checked-in artifacts under {@code
 * data/maps/analysis/spatial/}.
 */
public final class RegenerateSpatialAtlasCli {

    private RegenerateSpatialAtlasCli() {
    }

    /**
     * Regenerates every {@code *.json} map file in {@code args[0]} into a stamped
     * spatial atlas file in {@code args[1]}, named after the source map file's
     * basename (e.g. {@code Map1.json} -> {@code Map1.spatial.json}). Prints each
     * map's wall-clock generation time and the atlas's conservative retained-byte
     * estimate, so regeneration runs double as the measurement this task's
     * acceptance criteria require.
     *
     * @param args {@code [mapsDirectory, outputSpatialAtlasDirectory]}
     * @throws IllegalArgumentException if {@code args} doesn't have exactly two elements
     * @throws UncheckedIOException     if a map file can't be read, the output
     *                                  directory can't be created, or an atlas file
     *                                  can't be written
     */
    public static void main(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: RegenerateSpatialAtlasCli <mapsDir> <outputSpatialAtlasDir>");
        }
        Path mapsDir = Path.of(args[0]);
        Path outputDir = Path.of(args[1]);
        try {
            Files.createDirectories(outputDir);
            long totalStartNanos = System.nanoTime();
            long totalBytes = 0;
            try (Stream<Path> files = Files.list(mapsDir)) {
                for (Path mapFile : files.filter(p -> p.toString().endsWith(".json")).sorted(Comparator.naturalOrder()).toList()) {
                    String json = Files.readString(mapFile);
                    GridMap map = GridMapLoader.load(json);
                    long startNanos = System.nanoTime();
                    SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
                    long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;
                    long bytes = atlas.retainedBytesUpperBound();
                    totalBytes += bytes;
                    String baseName = mapFile.getFileName().toString().replaceAll("\\.json$", "");
                    Path outputFile = outputDir.resolve(baseName + ".spatial.json");
                    SpatialAtlasJson.write(atlas, outputFile);
                    System.out.println("Wrote " + outputFile + " (" + atlas.cellCount() + " cells, "
                            + elapsedMillis + " ms, " + bytes + " retained bytes upper bound)");
                }
            }
            long totalElapsedMillis = (System.nanoTime() - totalStartNanos) / 1_000_000;
            System.out.println("Total generation time: " + totalElapsedMillis + " ms; total retained bytes upper bound: "
                    + totalBytes + " (budget: 120000 ms / " + (32L * 1024 * 1024) + " bytes)");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
