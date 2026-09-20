package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Enumerates every {@link GameplanDefinition} available for one map/side out of a
 * directory of gameplan JSON files (roadmap I, P8a) — the "compatible tactic cards"
 * §10 needs a source for. A directory may hold gameplans for several maps and both
 * sides; files that don't match the requested map/side are silently skipped (the
 * normal case), while a file that matches but fails full validation is a genuine
 * authoring error and propagates loudly, exactly like {@link GameplanLoader} does for
 * one file. Returned in stable, {@code id}-sorted order — filesystem directory-listing
 * order is not guaranteed stable across platforms (roadmap 1.1's determinism contract),
 * and {@code engine.igl.TeamPlanEvaluator} consumes one RNG draw per candidate in list
 * order once wired to this catalog (a later slice), so this class's own contract must
 * not leak platform-dependent ordering into that draw sequence.
 */
public final class GameplanCatalog {

    private GameplanCatalog() {
    }

    /**
     * Loads every gameplan in {@code directory} that matches {@code map}/{@code side}.
     *
     * @param directory  a directory of gameplan JSON files, scanned non-recursively
     * @param map        the map to match against, and to validate each matching file
     *                   against (same role {@link GameplanLoader} already plays)
     * @param side       the side to match against
     * @param roleExists tests whether a slot's role name is a known role
     * @return every matching, fully-validated definition, sorted by {@code id}
     * @throws NullPointerException     if any argument is null
     * @throws UncheckedIOException     if {@code directory} cannot be listed or a
     *                                  matching file cannot be read
     * @throws IllegalArgumentException if a file whose top-level {@code mapId}/{@code
     *                                  side} match the request fails full validation
     */
    public static List<GameplanDefinition> load(
            Path directory, GridMap map, Side side, Predicate<String> roleExists) {
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(roleExists, "roleExists");

        List<GameplanDefinition> results = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, "*.json")) {
            for (Path entry : entries) {
                if (!matchesMapAndSide(entry, map.mapId(), side)) {
                    continue;
                }
                results.add(GameplanLoader.load(entry, map, roleExists));
            }
        } catch (IOException error) {
            throw new UncheckedIOException("failed to list gameplan directory: " + directory, error);
        }
        results.sort(Comparator.comparing(GameplanDefinition::id));
        return results;
    }

    /** Internal peek: reads only {@code mapId}/{@code side} to decide whether a file is
     *  even a candidate for full validation, without duplicating {@link GameplanLoader}'s
     *  own complete validation logic. A file that isn't a well-formed JSON object, or is
     *  missing/mistyped either field, is treated as non-matching rather than as an
     *  error — full malformed-content errors are reserved for files that DO claim to be
     *  for this exact map/side (see {@link #load}'s own Javadoc). */
    private static boolean matchesMapAndSide(Path file, MapId mapId, Side side) {
        String json;
        try {
            json = Files.readString(file);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read gameplan file: " + file, error);
        }
        Object parsed;
        try {
            parsed = JsonParser.parse(json);
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        if (!(parsed instanceof Map<?, ?> root)) {
            return false;
        }
        Object mapIdValue = root.get("mapId");
        Object sideValue = root.get("side");
        if (!(mapIdValue instanceof String mapIdText) || !(sideValue instanceof String sideText)) {
            return false;
        }
        if (!mapId.equals(new MapId(mapIdText))) {
            return false;
        }
        try {
            return side == Side.valueOf(sideText);
        } catch (IllegalArgumentException unknownSide) {
            return false;
        }
    }
}
