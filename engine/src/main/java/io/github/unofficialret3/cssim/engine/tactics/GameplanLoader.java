package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Loads Block I's version-one {@link GameplanDefinition} JSON without external
 * libraries, mirroring {@code engine.ai.RoleCatalogLoader}'s exact schema conventions
 * (unknown fields rejected to catch misspellings). Validation needs the target {@link
 * GridMap} (zone existence and static reachability from spawn) and a role-existence
 * check (role names) — a definition is only ever valid for one specific
 * map/role-catalog pair.
 */
public final class GameplanLoader {
    private GameplanLoader() {
    }

    /**
     * Loads a UTF-8 gameplan from an explicit path.
     *
     * @param path        JSON data file
     * @param map         the map this plan must be authored for
     * @param roleExists  tests whether a slot's role name is a known role
     * @return validated immutable definition
     * @throws NullPointerException     if any argument is null
     * @throws UncheckedIOException     if the file cannot be read
     * @throws IllegalArgumentException if the JSON or gameplan schema is invalid
     */
    public static GameplanDefinition load(Path path, GridMap map, Predicate<String> roleExists) {
        try {
            return load(Files.readString(path), map, roleExists);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read gameplan file: " + path, error);
        }
    }

    /**
     * Decodes a gameplan definition.
     *
     * @param json        complete JSON document
     * @param map         the map this plan must be authored for
     * @param roleExists  tests whether a slot's role name is a known role
     * @return validated immutable definition
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException for malformed JSON, unsupported schema
     *                                   versions, unknown/invalid fields, a mismatched
     *                                   map/side, an unreachable zone, an unknown role,
     *                                   an unsupported utility kind, or an unknown tag
     */
    public static GameplanDefinition load(String json, GridMap map, Predicate<String> roleExists) {
        Map<?, ?> root = object(JsonParser.parse(json), "root");
        fields(root, List.of("schemaVersion", "id", "revision", "mapId", "side", "displayName", "tags", "slots"));
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("unsupported gameplan schemaVersion; expected 1");
        }
        MapId mapId = new MapId(string(root, "mapId"));
        if (!mapId.equals(map.mapId())) {
            throw new IllegalArgumentException("gameplan mapId " + mapId + " does not match loaded map " + map.mapId());
        }
        Side side = side(string(root, "side"));
        Set<TacticArchetype> tags = tags(root);
        List<?> slotsArray = array(root.get("slots"), "slots");
        if (slotsArray.size() != 5) {
            throw new IllegalArgumentException("slots must have exactly five entries, got " + slotsArray.size());
        }
        List<GameplanSlot> slots = new ArrayList<>();
        for (Object slotValue : slotsArray) {
            slots.add(parseSlot(object(slotValue, "slots[]"), map, side, roleExists));
        }
        return new GameplanDefinition(string(root, "id"), string(root, "revision"), mapId, side,
                string(root, "displayName"), tags, slots);
    }

    private static GameplanSlot parseSlot(Map<?, ?> slotObject, GridMap map, Side side, Predicate<String> roleExists) {
        fields(slotObject, List.of("role", "zoneObjective", "utilityObjective"));
        String role = slotObject.containsKey("role") ? string(slotObject, "role") : "";
        if (!role.isBlank() && !roleExists.test(role)) {
            throw new IllegalArgumentException("unknown role: " + role);
        }
        ZoneId zoneObjective = zone(slotObject, "zoneObjective", map, side);
        Optional<UtilityObjective> utilityObjective = slotObject.containsKey("utilityObjective")
                ? Optional.of(parseUtilityObjective(object(slotObject.get("utilityObjective"), "slots[].utilityObjective"), map, side))
                : Optional.empty();
        return new GameplanSlot(role, zoneObjective, utilityObjective);
    }

    private static UtilityObjective parseUtilityObjective(Map<?, ?> objectMap, GridMap map, Side side) {
        fields(objectMap, List.of("kind", "zone"));
        String kindName = string(objectMap, "kind");
        UtilityKind kind;
        try {
            kind = UtilityKind.valueOf(kindName);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException("unknown utility kind: " + kindName);
        }
        if (kind == UtilityKind.MOLOTOV) {
            throw new IllegalArgumentException(
                    "Molotov utility objectives are not supported yet (no hazard-aware AI routing)");
        }
        return new UtilityObjective(kind, zone(objectMap, "zone", map, side));
    }

    /** Validates zone existence and static reachability from {@code side}'s spawn
     *  (roadmap I §4.3: "Reachability validation uses static connectivity from
     *  assigned spawns... Runtime obstruction still needs bounded retry/fallback" —
     *  the latter is TacticalAi's existing pathfinding concern, not this loader's). */
    private static ZoneId zone(Map<?, ?> objectMap, String field, GridMap map, Side side) {
        ZoneId zone = new ZoneId(string(objectMap, field));
        List<GridPosition> cells = map.walkableCellsInZone(zone);
        if (cells.isEmpty()) {
            throw new IllegalArgumentException(field + ": zone has no walkable cells: " + zone);
        }
        List<GridPosition> spawnCells = map.walkableCellsInZone(new ZoneId(side + "_SPAWN"));
        if (spawnCells.isEmpty()) {
            throw new IllegalArgumentException(field + ": " + side + " has no spawn zone on this map");
        }
        boolean reachable = spawnCells.stream().anyMatch(spawn ->
                cells.stream().anyMatch(target -> Pathfinder.findPath(map, spawn, target).isPresent()));
        if (!reachable) {
            throw new IllegalArgumentException(field + ": zone " + zone + " is not reachable from " + side + " spawn");
        }
        return zone;
    }

    private static Side side(String value) {
        try {
            return Side.valueOf(value);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException("unknown side: " + value);
        }
    }

    private static Set<TacticArchetype> tags(Map<?, ?> root) {
        List<?> tagsArray = array(root.get("tags"), "tags");
        Set<TacticArchetype> tags = new LinkedHashSet<>();
        for (Object tagValue : tagsArray) {
            if (!(tagValue instanceof String tagName)) {
                throw new IllegalArgumentException("tags must be strings");
            }
            try {
                tags.add(TacticArchetype.valueOf(tagName));
            } catch (IllegalArgumentException notFound) {
                throw new IllegalArgumentException("unknown tag: " + tagName);
            }
        }
        return tags;
    }

    private static Map<?, ?> object(Object value, String field) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(field + " must be an object");
        }
        return map;
    }

    private static List<?> array(Object value, String field) {
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException(field + " must be an array");
        }
        return list;
    }

    private static void fields(Map<?, ?> map, List<String> allowed) {
        for (Object key : map.keySet()) {
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException("unknown field: " + key);
            }
        }
    }

    private static String string(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof String text)) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return text;
    }

    private static int integer(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double number) || !Double.isFinite(number)
                || number != StrictMath.rint(number)) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return number.intValue();
    }
}
