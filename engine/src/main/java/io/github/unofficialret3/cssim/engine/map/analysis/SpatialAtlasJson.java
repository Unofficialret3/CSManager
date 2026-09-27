package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridMap;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Versioned, hashed, assumption-stamped offline codec for {@link SpatialAtlas}
 * (roadmap §2.1-B). A supplied artifact is either exactly right or rejected outright:
 * this codec never silently reconstructs or "repairs" malformed, stale or corrupt
 * input — a missing artifact for a map without one is {@link
 * SpatialAtlasRepository}'s job (deterministic reconstruction), not this codec's.
 *
 * Every array is validated for exact coverage, in-range references and finite scalar
 * domains before a single {@link SpatialAtlas} field is trusted, so a caller can never
 * observe a partially-validated atlas.
 */
public final class SpatialAtlasJson {

    /** This codec's on-disk schema version. Bump when the JSON shape itself changes
     *  (field added/removed/retyped) independent of {@link SpatialAtlasComputer#ANALYZER_VERSION}. */
    public static final int SCHEMA_VERSION = 1;

    private SpatialAtlasJson() {
    }

    /**
     * Encodes an atlas as JSON text, including a canonical payload checksum over its
     * own arrays (detects accidental corruption in transit/storage; it does not by
     * itself prove externally authored feature values are semantically correct).
     *
     * @param atlas the atlas to encode
     * @return the encoded JSON text
     * @throws NullPointerException if {@code atlas} is null
     */
    public static String encode(SpatialAtlas atlas) {
        Objects.requireNonNull(atlas, "atlas");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", atlas.identity().schemaVersion());
        root.put("analyzerVersion", atlas.identity().analyzerVersion());
        root.put("geometryHash", atlas.identity().geometryHash());
        root.put("movementModel", atlas.identity().movementModel());
        root.put("losModel", atlas.identity().losModel());
        root.put("width", atlas.width());
        root.put("height", atlas.height());
        int cellCount = atlas.cellCount();
        List<Integer> cellIds = new ArrayList<>(cellCount);
        List<Integer> components = new ArrayList<>(cellCount);
        List<Integer> flags = new ArrayList<>(cellCount);
        List<Double> clearance = new ArrayList<>(cellCount);
        List<Integer> neighborCount = new ArrayList<>(cellCount);
        List<Integer> escapeBranch = new ArrayList<>(cellCount);
        List<Object> approachesByCell = new ArrayList<>(cellCount);
        for (int worldId = 0; worldId < atlas.width() * atlas.height(); worldId++) {
            if (atlas.cellId(new io.github.unofficialret3.cssim.engine.map.GridPosition(
                    worldId % atlas.width(), worldId / atlas.width())) != worldId) {
                continue;
            }
            cellIds.add(worldId);
            CellGeometry g = atlas.geometry(worldId);
            components.add(g.component());
            flags.add(g.flags());
            clearance.add(g.clearanceCells());
            neighborCount.add(g.neighborCount());
            escapeBranch.add(g.escapeBranchCount());
            List<Map<String, Object>> approaches = new ArrayList<>();
            for (Approach a : atlas.approaches(worldId)) {
                approaches.add(obj("anchorId", a.anchorId(), "angularBin", a.angularBin(),
                        "rangeCells", a.rangeCells(), "visibilityBoundary", a.visibilityBoundary()));
            }
            approachesByCell.add(approaches);
        }
        root.put("cellIds", cellIds);
        root.put("component", components);
        root.put("flags", flags);
        root.put("clearanceCells", clearance);
        root.put("neighborCount", neighborCount);
        root.put("escapeBranchCount", escapeBranch);
        root.put("approaches", approachesByCell);
        root.put("payloadChecksum", payloadChecksum(cellIds, components, flags, clearance, neighborCount, escapeBranch, approachesByCell));
        return JsonWriter.write(root);
    }

    /**
     * Writes an encoded atlas to a file.
     *
     * @param atlas      the atlas to write
     * @param outputPath where to write it
     * @throws NullPointerException if either argument is null
     * @throws UncheckedIOException if the file cannot be written
     */
    public static void write(SpatialAtlas atlas, Path outputPath) {
        Objects.requireNonNull(outputPath, "outputPath");
        try {
            Files.writeString(outputPath, encode(atlas), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Decodes and strictly validates a supplied atlas artifact against an expected
     * live map. Rejects — never silently reconstructs or repairs — a missing required
     * field, unknown schema version, wrong payload checksum, out-of-range component/
     * anchor references, duplicate cell IDs, non-finite scalar data, or a geometry
     * hash that doesn't match {@code expectedMap}'s live canonical geometry.
     *
     * @param json        the artifact's JSON text
     * @param expectedMap the live map this artifact claims to describe
     * @return the decoded, fully validated atlas
     * @throws NullPointerException     if either argument is null
     * @throws IllegalArgumentException if the JSON is malformed or fails any
     *                                   validation rule described above
     */
    public static SpatialAtlas decode(String json, GridMap expectedMap) {
        Objects.requireNonNull(json, "json");
        Objects.requireNonNull(expectedMap, "expectedMap");
        Map<?, ?> root = object(JsonParser.parse(json));
        requireFields(root, "schemaVersion", "analyzerVersion", "geometryHash", "movementModel", "losModel",
                "width", "height", "cellIds", "component", "flags", "clearanceCells", "neighborCount",
                "escapeBranchCount", "approaches", "payloadChecksum");

        int schemaVersion = integer(root, "schemaVersion");
        if (schemaVersion != SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unknown spatial atlas schema version: " + schemaVersion
                    + " (expected " + SCHEMA_VERSION + ")");
        }
        String analyzerVersion = string(root, "analyzerVersion");
        if (!analyzerVersion.equals(SpatialAtlasComputer.ANALYZER_VERSION)) {
            throw new IllegalArgumentException("Stale spatial atlas: recorded analyzer version " + analyzerVersion
                    + " does not match live version " + SpatialAtlasComputer.ANALYZER_VERSION);
        }
        String geometryHash = string(root, "geometryHash");
        String liveGeometryHash = SpatialGeometryDigest.canonicalGeometryHash(expectedMap);
        if (!geometryHash.equals(liveGeometryHash)) {
            throw new IllegalArgumentException("Stale spatial atlas: recorded geometry hash " + geometryHash
                    + " does not match live map's geometry hash " + liveGeometryHash);
        }
        String movementModel = string(root, "movementModel");
        String losModel = string(root, "losModel");
        int width = integer(root, "width");
        int height = integer(root, "height");
        if (width != expectedMap.width() || height != expectedMap.height()) {
            throw new IllegalArgumentException("Spatial atlas dimensions do not match the live map");
        }

        List<Integer> cellIds = intList(root, "cellIds");
        List<Integer> components = intList(root, "component");
        List<Integer> flags = intList(root, "flags");
        List<Double> clearance = doubleList(root, "clearanceCells");
        List<Integer> neighborCount = intList(root, "neighborCount");
        List<Integer> escapeBranch = intList(root, "escapeBranchCount");
        List<?> approachesByCell = list(root, "approaches");
        int cellCount = cellIds.size();
        if (components.size() != cellCount || flags.size() != cellCount || clearance.size() != cellCount
                || neighborCount.size() != cellCount || escapeBranch.size() != cellCount
                || approachesByCell.size() != cellCount) {
            throw new IllegalArgumentException("Spatial atlas arrays have mismatched lengths");
        }

        String recordedChecksum = string(root, "payloadChecksum");
        String liveChecksum = payloadChecksum(cellIds, components, flags, clearance, neighborCount, escapeBranch, approachesByCell);
        if (!recordedChecksum.equals(liveChecksum)) {
            throw new IllegalArgumentException("Spatial atlas payload checksum mismatch - corrupt or hand-edited artifact");
        }

        int totalCells = width * height;
        int[] denseIndex = new int[totalCells];
        Arrays.fill(denseIndex, -1);
        int[] worldIdByCompact = new int[cellCount];
        for (int c = 0; c < cellCount; c++) {
            int worldId = cellIds.get(c);
            if (worldId < 0 || worldId >= totalCells) {
                throw new IllegalArgumentException("Spatial atlas cellId out of range: " + worldId);
            }
            if (denseIndex[worldId] != -1) {
                throw new IllegalArgumentException("Spatial atlas has a duplicate cellId: " + worldId);
            }
            int x = worldId % width;
            int y = worldId / width;
            if (!expectedMap.cellAt(x, y).walkable()) {
                throw new IllegalArgumentException("Spatial atlas cellId " + worldId + " is not walkable on the live map");
            }
            denseIndex[worldId] = c;
            worldIdByCompact[c] = worldId;
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean atlasHasCell = denseIndex[y * width + x] != -1;
                if (atlasHasCell != expectedMap.cellAt(x, y).walkable()) {
                    throw new IllegalArgumentException("Spatial atlas coverage does not match the live map's walkable cells");
                }
            }
        }

        int[] componentByCompact = new int[cellCount];
        int[] flagsByCompact = new int[cellCount];
        double[] clearanceByCompact = new double[cellCount];
        int[] neighborCountByCompact = new int[cellCount];
        int[] escapeBranchByCompact = new int[cellCount];
        for (int c = 0; c < cellCount; c++) {
            int component = components.get(c);
            if (component < 0 || component >= totalCells || denseIndex[component] < 0) {
                throw new IllegalArgumentException("Spatial atlas component references an invalid cell: " + component);
            }
            componentByCompact[c] = component;
            flagsByCompact[c] = flags.get(c);
            double clearanceValue = clearance.get(c);
            if (!Double.isFinite(clearanceValue) || clearanceValue < 0) {
                throw new IllegalArgumentException("Spatial atlas has non-finite/negative clearanceCells at cell " + worldIdByCompact[c]);
            }
            clearanceByCompact[c] = clearanceValue;
            int nc = neighborCount.get(c);
            if (nc < 0 || nc > 8) {
                throw new IllegalArgumentException("Spatial atlas neighborCount out of range at cell " + worldIdByCompact[c]);
            }
            neighborCountByCompact[c] = nc;
            int eb = escapeBranch.get(c);
            if (eb < 0 || eb > 4) {
                throw new IllegalArgumentException("Spatial atlas escapeBranchCount out of range at cell " + worldIdByCompact[c]);
            }
            escapeBranchByCompact[c] = eb;
        }

        int sectorEntries = cellCount * SpatialAtlasComputer.APPROACH_SECTORS;
        int[] approachAnchor = new int[sectorEntries];
        double[] approachRange = new double[sectorEntries];
        boolean[] approachBoundary = new boolean[sectorEntries];
        Arrays.fill(approachAnchor, -1);
        for (int c = 0; c < cellCount; c++) {
            for (Object entry : list(approachesByCell.get(c))) {
                Map<?, ?> a = object(entry);
                requireFields(a, "anchorId", "angularBin", "rangeCells", "visibilityBoundary");
                int anchorId = integer(a, "anchorId");
                int bin = integer(a, "angularBin");
                if (anchorId < 0 || anchorId >= totalCells || denseIndex[anchorId] < 0) {
                    throw new IllegalArgumentException("Spatial atlas approach anchor is invalid: " + anchorId);
                }
                if (bin < 0 || bin >= SpatialAtlasComputer.APPROACH_SECTORS) {
                    throw new IllegalArgumentException("Spatial atlas approach angularBin out of range: " + bin);
                }
                double range = number(a, "rangeCells");
                if (!Double.isFinite(range) || range < 0) {
                    throw new IllegalArgumentException("Spatial atlas approach rangeCells must be finite and nonnegative");
                }
                int slot = c * SpatialAtlasComputer.APPROACH_SECTORS + bin;
                if (approachAnchor[slot] != -1) {
                    throw new IllegalArgumentException("Spatial atlas has duplicate approach angularBin " + bin
                            + " at cell " + worldIdByCompact[c]);
                }
                approachAnchor[slot] = anchorId;
                approachRange[slot] = range;
                approachBoundary[slot] = (Boolean) a.get("visibilityBoundary");
            }
        }

        SpatialIdentity identity = new SpatialIdentity(schemaVersion, analyzerVersion, geometryHash, movementModel, losModel);
        return new SpatialAtlas(identity, width, height, denseIndex, worldIdByCompact, componentByCompact,
                flagsByCompact, clearanceByCompact, neighborCountByCompact, escapeBranchByCompact,
                approachAnchor, approachRange, approachBoundary);
    }

    /**
     * Reads and decodes a supplied artifact file.
     *
     * @param path        the artifact file
     * @param expectedMap the live map it claims to describe
     * @return the decoded, validated atlas
     * @throws NullPointerException     if either argument is null
     * @throws UncheckedIOException     if the file cannot be read
     * @throws IllegalArgumentException if validation fails, per {@link #decode}
     */
    public static SpatialAtlas read(Path path, GridMap expectedMap) {
        Objects.requireNonNull(path, "path");
        try {
            return decode(Files.readString(path, StandardCharsets.UTF_8), expectedMap);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Computes the canonical payload checksum over an atlas's encoded arrays —
     * package-visible so tests can recompute a matching checksum after deliberately
     * corrupting one structural field, isolating that field's own validation rule
     * from this checksum's own (separately tested) rejection.
     */
    static String payloadChecksum(List<Integer> cellIds, List<Integer> components, List<Integer> flags,
            List<Double> clearance, List<Integer> neighborCount, List<Integer> escapeBranch, List<?> approachesByCell) {
        StringBuilder text = new StringBuilder();
        appendIntList(text, "cellIds", cellIds);
        appendIntList(text, "component", components);
        appendIntList(text, "flags", flags);
        text.append("clearanceCells=");
        for (double v : clearance) {
            text.append(v).append(',');
        }
        appendIntList(text, "neighborCount", neighborCount);
        appendIntList(text, "escapeBranchCount", escapeBranch);
        text.append("approaches=");
        for (Object cellApproaches : approachesByCell) {
            for (Object entry : list(cellApproaches)) {
                Map<?, ?> a = object(entry);
                // Values may be actual Integer/Double (fresh from encode()) or Double
                // (parsed back from JSON, which has no integer type) - normalize through
                // Number so the checksum is stable regardless of which path produced it.
                int anchorId = ((Number) a.get("anchorId")).intValue();
                int angularBin = ((Number) a.get("angularBin")).intValue();
                double rangeCells = ((Number) a.get("rangeCells")).doubleValue();
                text.append(anchorId).append(':').append(angularBin).append(':')
                        .append(rangeCells).append(':').append(a.get("visibilityBoundary")).append(';');
            }
            text.append('|');
        }
        return SpatialGeometryDigest.sha256Hex(text.toString());
    }

    private static void appendIntList(StringBuilder text, String name, List<Integer> values) {
        text.append(name).append('=');
        for (int v : values) {
            text.append(v).append(',');
        }
        text.append(';');
    }

    private static Map<String, Object> obj(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    private static void requireFields(Map<?, ?> map, String... fields) {
        for (String field : fields) {
            if (!map.containsKey(field)) {
                throw new IllegalArgumentException("Spatial atlas artifact missing required field: " + field);
            }
        }
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException("Expected object");
        }
        return m;
    }

    private static List<?> list(Object v) {
        if (!(v instanceof List<?> l)) {
            throw new IllegalArgumentException("Expected array");
        }
        return l;
    }

    private static List<?> list(Map<?, ?> v, String key) {
        return list(v.get(key));
    }

    private static String string(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof String s)) {
            throw new IllegalArgumentException("Expected string: " + key);
        }
        return s;
    }

    private static int integer(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || n.doubleValue() != Math.floor(n.doubleValue()) || Double.isInfinite(n.doubleValue())) {
            throw new IllegalArgumentException("Expected integer: " + key);
        }
        return n.intValue();
    }

    private static double number(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n)) {
            throw new IllegalArgumentException("Expected number: " + key);
        }
        return n.doubleValue();
    }

    private static List<Integer> intList(Map<?, ?> v, String key) {
        List<Integer> result = new ArrayList<>();
        for (Object o : list(v, key)) {
            if (!(o instanceof Number n) || n.doubleValue() != Math.floor(n.doubleValue()) || Double.isInfinite(n.doubleValue())) {
                throw new IllegalArgumentException("Expected integer array: " + key);
            }
            result.add(n.intValue());
        }
        return result;
    }

    private static List<Double> doubleList(Map<?, ?> v, String key) {
        List<Double> result = new ArrayList<>();
        for (Object o : list(v, key)) {
            if (!(o instanceof Number n)) {
                throw new IllegalArgumentException("Expected number array: " + key);
            }
            result.add(n.doubleValue());
        }
        return result;
    }
}
