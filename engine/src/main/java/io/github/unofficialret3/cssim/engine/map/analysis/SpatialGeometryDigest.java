package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Canonical, replay-stable digests of a {@link GridMap}'s content (roadmap §2.1-B) —
 * shared by {@link SpatialAtlasComputer}/{@link SpatialAtlasJson} (atlas identity and
 * artifact staleness detection) and {@code engine.replay.RoundContent#hash} (pinning
 * spatial reconstruction identity in replay provenance), so both paths agree on
 * exactly one canonical encoding rather than each hashing independently.
 *
 * Both digests use explicit length-prefixed fields, never ambiguous delimiter
 * concatenation (e.g. the zone name {@code "A"} followed by {@code "BC"} must never
 * hash the same as {@code "AB"} followed by {@code "C"}).
 */
public final class SpatialGeometryDigest {

    private SpatialGeometryDigest() {
    }

    /**
     * Computes the canonical geometry digest: width, height, cell size, and every
     * row-major cell's walkable/blocksSight/cover/authored-zone facts. Excludes the
     * map's pool alias ({@link io.github.unofficialret3.cssim.engine.map.MapId}) and
     * source filename entirely, so this digest is stable across an authored
     * {@code untitled} map being remapped to a pool alias like {@code Map3} (see
     * {@code batch.MatchInputs}'s remapping).
     *
     * @param map the map to digest
     * @return lowercase hex-encoded SHA-256 digest
     * @throws NullPointerException if {@code map} is null
     */
    public static String canonicalGeometryHash(GridMap map) {
        Objects.requireNonNull(map, "map");
        StringBuilder text = new StringBuilder();
        text.append("w=").append(map.width()).append(";h=").append(map.height())
                .append(";cs=").append(map.cellSize()).append(";cells=");
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                var cell = map.cellAt(x, y);
                text.append(cell.walkable() ? '1' : '0')
                        .append(cell.blocksSight() ? '1' : '0')
                        .append(cell.cover() ? '1' : '0');
                appendLengthPrefixed(text, cell.zoneId() == null ? "" : cell.zoneId().value());
                text.append(';');
            }
        }
        return sha256Hex(text.toString());
    }

    /**
     * Computes the effective derived-zone digest: sorted derived zone names, each with
     * its deduplicated, sorted, row-major world cell IDs. Deliberately excludes
     * authored zones (already covered by {@link #canonicalGeometryHash}) — this digest
     * exists specifically to detect a derived-zone coordinate change (e.g. a template's
     * generated staging point moving one cell) while every authored cell and plan
     * stays byte-identical, which {@link #canonicalGeometryHash} alone cannot see.
     *
     * @param map the map to digest, with derived zones already installed via {@link
     *            GridMap#withDerivedZones}
     * @return lowercase hex-encoded SHA-256 digest
     * @throws NullPointerException if {@code map} is null
     */
    public static String effectiveZoneDigest(GridMap map) {
        Objects.requireNonNull(map, "map");
        Map<ZoneId, List<GridPosition>> derived = map.derivedZones();
        Map<String, List<Integer>> byName = new TreeMap<>();
        for (Map.Entry<ZoneId, List<GridPosition>> entry : derived.entrySet()) {
            List<Integer> ids = new ArrayList<>();
            for (GridPosition cell : entry.getValue()) {
                ids.add(cell.y() * map.width() + cell.x());
            }
            List<Integer> sorted = ids.stream().distinct().sorted().toList();
            byName.put(entry.getKey().value(), sorted);
        }
        StringBuilder text = new StringBuilder("zones=");
        for (Map.Entry<String, List<Integer>> entry : byName.entrySet()) {
            appendLengthPrefixed(text, entry.getKey());
            text.append('=').append(entry.getValue().size()).append(':');
            for (int id : entry.getValue()) {
                text.append(id).append(',');
            }
            text.append(';');
        }
        return sha256Hex(text.toString());
    }

    private static void appendLengthPrefixed(StringBuilder text, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        text.append(bytes.length).append(':').append(value);
    }

    /**
     * Computes a value's SHA-256 as lowercase hex.
     *
     * @param text the text to hash, encoded as UTF-8
     * @return lowercase hex-encoded SHA-256
     */
    static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
