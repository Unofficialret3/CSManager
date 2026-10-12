package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Canonical J setup manifest with content-checked external round templates.
 * This is a setup transport, not a self-contained replay or accepted-input journal.
 */
public final class FullMatchManifest {
    /** Static codec only; no mutable serializer state. */
    private FullMatchManifest() { }

    /** Encodes identities, explicit pool order, lifecycle bounds and actual content hashes.
     * Neutral pools retain schema 2 bytes; schema 3 records knowledge for every map in a mixed pool.
     * @param setup validated full-match foundation
     * @return canonical JSON
     * @throws NullPointerException if setup is null
     * @throws IllegalArgumentException if a round contains unsupported custom role content
     */
    public static String write(FullMatchSetup setup) {
        Objects.requireNonNull(setup, "setup");
        var f = setup.format();
        boolean neutral = setup.mapPool().stream().allMatch(round -> round.mapKnowledge().isNeutral());
        return JsonWriter.write(object("schemaVersion", neutral ? 2 : 3,
                "teamA", roster(setup.teamA()), "teamB", roster(setup.teamB()),
                "format", object("bestOf", f.bestOf(), "regulationRoundsPerHalf", f.regulationRoundsPerHalf(),
                        "overtimeRoundsPerHalf", f.overtimeRoundsPerHalf(),
                        "maxRoundsPerMap", f.maxRoundsPerMap(), "maxTicksPerSeries", f.maxTicksPerSeries()),
                "mapPool", setup.mapPool().stream().map(round -> neutral
                        ? object("mapId", round.map().mapId().value(), "contentHash", RoundContent.hash(round))
                        : object("mapId", round.map().mapId().value(), "contentHash", RoundContent.hash(round),
                                "mapKnowledge", MapKnowledgeJson.encode(round.mapKnowledge()))).toList()));
    }

    /** Resolves and verifies all round templates before constructing a setup.
     * Recorded knowledge replaces supplied knowledge; schema 2 explicitly supplies neutral values.
     * All other template content must still match its recorded hash.
     * @param json manifest JSON
     * @param availableContent map-ID lookup; its iteration order is irrelevant
     * @return validated setup in the manifest's explicit pool order
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException for invalid schema, fields, identities or mismatching content
     */
    public static FullMatchSetup read(String json, Map<MapId, RoundSetup> availableContent) {
        Objects.requireNonNull(json, "json");
        Objects.requireNonNull(availableContent, "availableContent");
        var root = fields(JsonParser.parse(json), "schemaVersion", "teamA", "teamB", "format", "mapPool");
        int version = integer(root.get("schemaVersion"));
        if (version != 2 && version != 3) throw new IllegalArgumentException("Unsupported manifest schema; pre-J09 content requires its pinned engine");
        var f = fields(root.get("format"), "bestOf", "regulationRoundsPerHalf", "overtimeRoundsPerHalf",
                "maxRoundsPerMap", "maxTicksPerSeries");
        var format = new MatchFormat(integer(f.get("bestOf")), integer(f.get("regulationRoundsPerHalf")),
                integer(f.get("overtimeRoundsPerHalf")), integer(f.get("maxRoundsPerMap")),
                integer(f.get("maxTicksPerSeries")));
        List<RoundSetup> pool = new ArrayList<>();
        for (Object value : list(root.get("mapPool"))) {
            var entry = version == 2 ? fields(value, "mapId", "contentHash") : fields(value, "mapId", "contentHash", "mapKnowledge");
            var id = new MapId(string(entry.get("mapId")));
            RoundSetup round = availableContent.get(id);
            if (round == null || !round.map().mapId().equals(id))
                throw new IllegalArgumentException("Missing or changed round content: " + id.value());
            var knowledge = version == 2
                    ? MapKnowledge.neutral(id, round.players().stream().map(RoundSetup.PlayerSetup::id).toList())
                    : MapKnowledgeJson.decode(entry.get("mapKnowledge"));
            round = round.withMapKnowledge(knowledge);
            if (!RoundContent.hash(round).equals(string(entry.get("contentHash"))))
                throw new IllegalArgumentException("Missing or changed round content: " + id.value());
            pool.add(round);
        }
        return new FullMatchSetup(roster(root.get("teamA")), roster(root.get("teamB")), pool, format);
    }

    /** Roster array order is semantically significant, unlike lookup map order. */
    private static Map<String, Object> roster(TeamRoster roster) {
        return object("id", roster.id().value(), "players", roster.players().stream().map(PlayerId::value).toList());
    }

    /** Domain constructors reject duplicate roster entries after strict decoding. */
    private static TeamRoster roster(Object value) {
        var r = fields(value, "id", "players");
        return new TeamRoster(new TeamId(string(r.get("id"))),
                list(r.get("players")).stream().map(p -> new PlayerId(integer(p))).toList());
    }

    /** Fixed key order avoids dependence on unspecified map iteration. */
    private static Map<String, Object> object(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    /** Rejects unknown and missing fields instead of silently applying defaults. */
    private static Map<?, ?> fields(Object value, String... names) {
        if (!(value instanceof Map<?, ?> map) || map.size() != names.length)
            throw new IllegalArgumentException("Unexpected object fields");
        for (String name : names) if (!map.containsKey(name))
            throw new IllegalArgumentException("Missing field: " + name);
        return map;
    }

    /** Input types are checked before casting to keep malformed data errors explicit. */
    private static List<?> list(Object value) {
        if (!(value instanceof List<?> list)) throw new IllegalArgumentException("Expected array");
        return list;
    }

    /** Numbers cannot coerce to identity strings. */
    private static String string(Object value) {
        if (!(value instanceof String text)) throw new IllegalArgumentException("Expected string");
        return text;
    }

    /** JSON doubles are accepted only when exactly representable in an int. */
    private static int integer(Object value) {
        if (!(value instanceof Number number)) throw new IllegalArgumentException("Expected integer");
        double d = number.doubleValue();
        if (!Double.isFinite(d) || d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Integer out of range");
        return (int) d;
    }
}
