package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.core.MapKnowledge;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Canonical, strictly versioned transport for one frozen map-knowledge snapshot. */
public final class MapKnowledgeJson {
    /** Static codec; no mutable serializer state is needed. */
    private MapKnowledgeJson() { }

    /** Encodes exact values in policy/map/player key order and ascending player identity order.
     * @param knowledge frozen knowledge for a known map and roster
     * @return canonical JSON-compatible object
     * @throws NullPointerException if knowledge is null
     * @throws IllegalArgumentException if the map identity is null or blank
     */
    public static Map<String, Object> encode(MapKnowledge knowledge) {
        Objects.requireNonNull(knowledge, "knowledge");
        String mapId = identity(knowledge.mapId().value());
        var players = new ArrayList<Object>();
        for (var entry : knowledge.players()) players.add(object("playerId", entry.playerId().value(), "value", entry.value()));
        return object("policy", MapKnowledge.POLICY, "mapId", mapId, "players", players);
    }

    /** Decodes exact fields and validates policy, numeric bounds and unique player identities.
     * Map membership and complete roster coverage are checked when attaching to a round.
     * @param value JSON-compatible knowledge object
     * @return frozen knowledge with canonical player order and unrounded values
     * @throws IllegalArgumentException if fields, policy, identity or numeric values are invalid
     */
    public static MapKnowledge decode(Object value) {
        var root = fields(value, "policy", "mapId", "players");
        if (!MapKnowledge.POLICY.equals(root.get("policy"))) throw new IllegalArgumentException("Unknown map knowledge policy");
        String mapId = identity(root.get("mapId"));
        if (!(root.get("players") instanceof List<?> values)) throw new IllegalArgumentException("Knowledge players must be an array");
        var players = new ArrayList<MapKnowledge.Entry>();
        for (Object item : values) {
            var entry = fields(item, "playerId", "value");
            double id = number(entry.get("playerId"));
            if (id != Math.rint(id) || id < Integer.MIN_VALUE || id > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Knowledge playerId must be an int");
            players.add(new MapKnowledge.Entry(new PlayerId((int) id), number(entry.get("value"))));
        }
        return new MapKnowledge(new MapId(mapId), players);
    }

    /** Fixed key order makes hashing and replay transport use identical bytes. */
    private static Map<String, Object> object(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }
    /** Exact fields reject misspellings and future policies rather than defaulting. */
    private static Map<?, ?> fields(Object value, String... names) {
        if (!(value instanceof Map<?, ?> map) || map.size() != names.length || !map.keySet().containsAll(List.of(names)))
            throw new IllegalArgumentException("Unexpected map knowledge fields");
        return map;
    }
    /** Missing map identity never falls back to a pool index. */
    private static String identity(Object value) {
        if (!(value instanceof String text) || text.isBlank()) throw new IllegalArgumentException("Knowledge mapId must be a nonblank string");
        return text;
    }
    /** Numbers remain doubles without truncation or rounding. */
    private static double number(Object value) {
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue()))
            throw new IllegalArgumentException("Knowledge value must be a finite number");
        return number.doubleValue();
    }
}
