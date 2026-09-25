package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.ContactPoint;
import io.github.unofficialret3.cssim.engine.map.analysis.DenseContactFieldComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.DenseContactFieldJson;
import io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeField;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Regenerates every map's DENSE, sampled T/CT contact-timing field (see {@link
 * DenseContactFieldComputer}) — a separate, offline, run-by-choice research artifact for
 * a future facing-integration follow-up, NOT the per-match stamped {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis} that {@link
 * RegenerateAnalysisCli} regenerates. Run via the {@code tools} module's {@code
 * regenerateDenseContactField} Gradle task.
 */
public final class RegenerateDenseContactFieldCli {

    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId CT_SPAWN = new ZoneId("CT_SPAWN");

    private RegenerateDenseContactFieldCli() {
    }

    /**
     * Regenerates every {@code *.json} map file in {@code args[0]} into a dense contact
     * field file in {@code args[1]}. Each output file is named after the source map
     * file's basename (e.g. {@code Map1.json} → {@code Map1.dense-contact-field.json}),
     * not the map's internal {@code mapId} field.
     *
     * @param args {@code [mapsDirectory, outputDenseContactDirectory]}
     * @throws IllegalArgumentException if {@code args} doesn't have exactly two elements
     * @throws UncheckedIOException     if a map file can't be read, the output directory
     *                                  can't be created, or an output file can't be written
     */
    public static void main(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: RegenerateDenseContactFieldCli <mapsDir> <outputDenseContactDir>");
        }
        Path mapsDir = Path.of(args[0]);
        Path outputDir = Path.of(args[1]);
        try {
            Files.createDirectories(outputDir);
            try (Stream<Path> files = Files.list(mapsDir)) {
                for (Path mapFile : files.filter(p -> p.toString().endsWith(".json")).sorted(Comparator.naturalOrder()).toList()) {
                    String json = Files.readString(mapFile);
                    GridMap map = GridMapLoader.load(json);
                    TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);
                    TravelTimeField ctField = TravelTimeComputer.compute(map, CT_SPAWN);
                    List<ContactPoint> contactPoints = DenseContactFieldComputer.compute(map, tField, ctField);
                    String baseName = mapFile.getFileName().toString().replaceAll("\\.json$", "");
                    Path outputFile = outputDir.resolve(baseName + ".dense-contact-field.json");
                    DenseContactFieldJson.write(map.mapId(), DenseContactFieldComputer.SAMPLE_STRIDE, contactPoints, outputFile);
                    System.out.println("Wrote " + outputFile + " (" + contactPoints.size() + " contact points)");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
