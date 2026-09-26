package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Stamped file codec for {@link MapAnalysis} (roadmap gate 2, §2.10) — every
 * analysis file records the source map's SHA-256 and the {@link
 * MapAnalyzer#ANALYZER_VERSION} that produced it; {@link #loadStamped} refuses to
 * return an analysis whose stamp doesn't match the live map file and the live
 * analyzer version, so a match can never silently run against stale routes.
 */
public final class MapAnalysisJson {

    private MapAnalysisJson() {
    }

    /**
     * Computes a file's SHA-256, as lowercase hex — the same hash gate 1 recorded
     * by hand for the frozen map pool.
     *
     * @param file the file to hash
     * @return lowercase hex-encoded SHA-256
     * @throws UncheckedIOException if {@code file} cannot be read
     */
    public static String sha256(Path file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(Files.readAllBytes(file));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is a required JDK algorithm", e);
        }
    }

    /**
     * Writes a stamped analysis file.
     *
     * @param analysis       the analysis to write
     * @param sourceMapSha256 the source map file's SHA-256 at generation time (see
     *                        {@link #sha256})
     * @param outputPath     where to write the file
     * @throws NullPointerException if any argument is null
     * @throws UncheckedIOException if the file cannot be written
     */
    public static void writeStamped(MapAnalysis analysis, String sourceMapSha256, Path outputPath) {
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(sourceMapSha256, "sourceMapSha256");
        Objects.requireNonNull(outputPath, "outputPath");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 2);
        root.put("mapId", analysis.mapId().value());
        root.put("analyzerVersion", analysis.analyzerVersion());
        root.put("sourceMapSha256", sourceMapSha256);
        root.put("tTravelTime", field(analysis.tTravelTime()));
        root.put("ctTravelTime", field(analysis.ctTravelTime()));
        root.put("tEntries", analysis.tEntries().stream().map(MapAnalysisJson::entry).toList());
        root.put("ctEntries", analysis.ctEntries().stream().map(MapAnalysisJson::entry).toList());
        root.put("controlPoint", analysis.controlPoint().map(ZoneId::value).orElse(null));
        root.put("ctRotationPathCells", analysis.ctRotationPathCells().stream().map(MapAnalysisJson::cell).toList());
        root.put("contactPoints", analysis.contactPoints().stream().map(c -> obj(
                "tCell", cell(c.tCell()), "ctCell", cell(c.ctCell()), "tick", c.tick())).toList());
        root.put("eligibility", analysis.eligibility().stream().map(e -> obj(
                "templateId", e.templateId(), "site", e.site().orElse(null),
                "eligible", e.eligible(), "reason", e.reason())).toList());
        try {
            Files.writeString(outputPath, JsonWriter.write(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Loads a stamped analysis, verifying it against the live source map and the
     * live analyzer version.
     *
     * @param analysisPath the stamped analysis file
     * @param sourceMapPath the live source map file it claims to describe
     * @return the loaded analysis
     * @throws NullPointerException  if either argument is null
     * @throws UncheckedIOException  if either file cannot be read
     * @throws IllegalStateException if the recorded source-map hash doesn't match
     *                                {@code sourceMapPath}'s live hash, or the
     *                                recorded analyzer version doesn't match {@link
     *                                MapAnalyzer#ANALYZER_VERSION}
     * @throws IllegalArgumentException if the file's JSON is malformed
     */
    public static MapAnalysis loadStamped(Path analysisPath, Path sourceMapPath) {
        Objects.requireNonNull(analysisPath, "analysisPath");
        Objects.requireNonNull(sourceMapPath, "sourceMapPath");
        String json;
        try {
            json = Files.readString(analysisPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<?, ?> root = object(JsonParser.parse(json));
        if (integer(root, "analyzerVersion") != MapAnalyzer.ANALYZER_VERSION) {
            throw new IllegalStateException("Stale analysis: recorded analyzer version "
                    + integer(root, "analyzerVersion") + " does not match live version "
                    + MapAnalyzer.ANALYZER_VERSION + " for " + analysisPath
                    + " - regenerate this map's analysis file");
        }
        String liveHash = sha256(sourceMapPath);
        String recordedHash = string(root, "sourceMapSha256");
        if (!liveHash.equals(recordedHash)) {
            throw new IllegalStateException("Stale analysis: source map hash " + liveHash
                    + " does not match the analysis file's recorded hash " + recordedHash
                    + " for " + analysisPath + " - regenerate this map's analysis file");
        }
        return decode(root);
    }

    /**
     * Decodes a stamped analysis from an in-memory JSON string, verifying only the
     * live {@link MapAnalyzer#ANALYZER_VERSION} stamp — <strong>not</strong> the
     * source-map hash that {@link #loadStamped(Path, Path)} also checks. That check
     * needs to re-hash a live filesystem {@link Path}, which isn't available for
     * bundled content (e.g. the active match pool, loaded from a classpath
     * resource): bundled analysis files are trusted, build-paired data, the same
     * way every other bundled asset (maps, rosters, phase-plans, templates)
     * already carries zero runtime hash verification. Use {@link
     * #loadStamped(Path, Path)} instead for anything reading from a live,
     * independently-editable filesystem location (the analysis editor, {@code
     * RegenerateAnalysisCli}, tests) — there, the staleness check is exactly the
     * point.
     *
     * @param json the stamped analysis file's content
     * @return the loaded analysis
     * @throws NullPointerException      if {@code json} is null
     * @throws IllegalStateException     if the recorded analyzer version doesn't
     *                                   match {@link MapAnalyzer#ANALYZER_VERSION}
     * @throws IllegalArgumentException if the JSON is malformed
     */
    public static MapAnalysis decode(String json) {
        Objects.requireNonNull(json, "json");
        Map<?, ?> root = object(JsonParser.parse(json));
        if (integer(root, "analyzerVersion") != MapAnalyzer.ANALYZER_VERSION) {
            throw new IllegalStateException("Stale analysis: recorded analyzer version "
                    + integer(root, "analyzerVersion") + " does not match live version "
                    + MapAnalyzer.ANALYZER_VERSION + " - regenerate this map's analysis file");
        }
        return decode(root);
    }

    private static MapAnalysis decode(Map<?, ?> root) {
        MapId mapId = new MapId(string(root, "mapId"));
        int analyzerVersion = integer(root, "analyzerVersion");
        TravelTimeField tField = field(object(root.get("tTravelTime")));
        TravelTimeField ctField = field(object(root.get("ctTravelTime")));
        List<SiteEntry> tEntries = list(root, "tEntries").stream().map(e -> entry(object(e), Side.T)).toList();
        List<SiteEntry> ctEntries = list(root, "ctEntries").stream().map(e -> entry(object(e), Side.CT)).toList();
        Optional<ZoneId> controlPoint = root.get("controlPoint") instanceof String s
                ? Optional.of(new ZoneId(s)) : Optional.empty();
        List<GridPosition> rotationPath = list(root, "ctRotationPathCells").stream()
                .map(c -> cell(object(c))).toList();
        List<ContactPoint> contactPoints = list(root, "contactPoints").stream().map(c -> {
            var m = object(c);
            return new ContactPoint(cell(object(m.get("tCell"))), cell(object(m.get("ctCell"))), integer(m, "tick"));
        }).toList();
        List<TemplateEligibility> eligibility = list(root, "eligibility").stream().map(e -> {
            var m = object(e);
            Optional<String> site = m.get("site") instanceof String s ? Optional.of(s) : Optional.empty();
            return new TemplateEligibility(string(m, "templateId"), site,
                    (Boolean) m.get("eligible"), string(m, "reason"));
        }).toList();
        return new MapAnalysis(mapId, analyzerVersion, tField, ctField, tEntries, ctEntries,
                controlPoint, rotationPath, contactPoints, eligibility);
    }

    private static Map<String, Object> field(TravelTimeField f) {
        List<List<Double>> rows = new ArrayList<>();
        for (double[] row : f.ticks()) {
            List<Double> encoded = new ArrayList<>();
            for (double v : row) {
                encoded.add(Double.isInfinite(v) ? null : v);
            }
            rows.add(encoded);
        }
        return obj("width", f.width(), "height", f.height(), "ticks", rows);
    }

    private static TravelTimeField field(Map<?, ?> m) {
        int width = integer(m, "width");
        int height = integer(m, "height");
        List<?> rows = list(m, "ticks");
        double[][] ticks = new double[height][width];
        for (int y = 0; y < height; y++) {
            List<?> row = (List<?>) rows.get(y);
            for (int x = 0; x < width; x++) {
                Object v = row.get(x);
                ticks[y][x] = v == null ? Double.POSITIVE_INFINITY : ((Number) v).doubleValue();
            }
        }
        return new TravelTimeField(width, height, ticks);
    }

    private static Map<String, Object> entry(SiteEntry e) {
        return obj("site", e.site().value(), "side", e.side().name(), "derivedZoneId", e.derivedZoneId().value(),
                "cells", e.cells().stream().map(MapAnalysisJson::cell).toList(), "stagingPoint", cell(e.stagingPoint()),
                "holdPosition", cell(e.holdPosition()));
    }

    private static SiteEntry entry(Map<?, ?> m, Side expectedSide) {
        Side side = Side.valueOf(string(m, "side"));
        if (side != expectedSide) {
            throw new IllegalArgumentException("entry side " + side + " does not match expected " + expectedSide);
        }
        List<GridPosition> cells = list(m, "cells").stream().map(c -> cell(object(c))).toList();
        return new SiteEntry(new ZoneId(string(m, "site")), side, new ZoneId(string(m, "derivedZoneId")),
                cells, cell(object(m.get("stagingPoint"))), cell(object(m.get("holdPosition"))));
    }

    private static Map<String, Object> cell(GridPosition p) {
        return obj("x", p.x(), "y", p.y());
    }

    private static GridPosition cell(Map<?, ?> m) {
        return new GridPosition(integer(m, "x"), integer(m, "y"));
    }

    private static Map<String, Object> obj(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("Expected object");
        return m;
    }

    private static List<?> list(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof List<?> l)) throw new IllegalArgumentException("Expected array: " + key);
        return l;
    }

    private static String string(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof String s)) throw new IllegalArgumentException("Expected string: " + key);
        return s;
    }

    private static int integer(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || n.doubleValue() != (int) n.doubleValue()) {
            throw new IllegalArgumentException("Expected integer: " + key);
        }
        return n.intValue();
    }
}
