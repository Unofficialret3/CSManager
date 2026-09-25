package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * File codec for {@link DenseContactFieldComputer}'s output — a separate, deliberately
 * simpler sibling of {@link MapAnalysisJson}, kept in its own file rather than folded
 * into it. This project's other JSON codecs (e.g. {@link MapAnalysisJson},
 * {@code engine.tactics.TacticsJson}) each keep their own small {@code obj}/{@code
 * object}/{@code list}/{@code integer}/{@code cell}-style helpers rather than sharing
 * one common implementation across codecs; this class follows that same convention.
 *
 * <p>Unlike {@link MapAnalysisJson}, this codec has NO SHA-256 source-map stamping and no
 * staleness enforcement on load: the dense contact field is offline research data for a
 * future facing-integration follow-up, not safety-critical match data consumed by a real
 * match — there is no risk of a match silently running against a stale computation,
 * because nothing in the match-loading path reads this file at all. {@link #load} simply
 * trusts whatever is on disk.
 */
public final class DenseContactFieldJson {

    private DenseContactFieldJson() {
    }

    /**
     * Writes a dense contact field file.
     *
     * @param mapId          the source map's identifier
     * @param sampleStride   the candidate-sampling stride used to produce {@code
     *                       contactPoints} (see {@link DenseContactFieldComputer#SAMPLE_STRIDE})
     * @param contactPoints  the contact points to write, in whatever order they're given
     * @param outputPath     where to write the file
     * @throws NullPointerException if any argument, or any element of {@code
     *                               contactPoints}, is null
     * @throws UncheckedIOException if the file cannot be written
     */
    public static void write(MapId mapId, int sampleStride, List<ContactPoint> contactPoints, Path outputPath) {
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(contactPoints, "contactPoints");
        Objects.requireNonNull(outputPath, "outputPath");
        List<Map<String, Object>> encoded = new ArrayList<>();
        for (ContactPoint c : contactPoints) {
            Objects.requireNonNull(c, "contactPoints element");
            encoded.add(obj("tCell", cell(c.tCell()), "ctCell", cell(c.ctCell()), "tick", c.tick()));
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 1);
        root.put("mapId", mapId.value());
        root.put("sampleStride", sampleStride);
        root.put("contactPoints", encoded);
        try {
            Files.writeString(outputPath, JsonWriter.write(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Loads a dense contact field file's contact points, for round-trip testability and
     * future consumers of the raw dataset (e.g. a facing-integration follow-up). Unlike
     * {@link MapAnalysisJson#loadStamped}, this performs no staleness check against any
     * live source map.
     *
     * @param inputPath the dense contact field file to load
     * @return the file's contact points, in the order they were written
     * @throws NullPointerException     if {@code inputPath} is null
     * @throws UncheckedIOException     if the file cannot be read
     * @throws IllegalArgumentException if the file's JSON is malformed
     */
    public static List<ContactPoint> load(Path inputPath) {
        Objects.requireNonNull(inputPath, "inputPath");
        String json;
        try {
            json = Files.readString(inputPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<?, ?> root = object(JsonParser.parse(json));
        List<ContactPoint> result = new ArrayList<>();
        for (Object o : list(root, "contactPoints")) {
            Map<?, ?> m = object(o);
            result.add(new ContactPoint(cell(object(m.get("tCell"))), cell(object(m.get("ctCell"))), integer(m, "tick")));
        }
        return result;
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

    private static int integer(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || n.doubleValue() != (int) n.doubleValue()) {
            throw new IllegalArgumentException("Expected integer: " + key);
        }
        return n.intValue();
    }
}
