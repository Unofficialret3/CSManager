package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Explicit file inputs with bundled defaults for installed CLI and desktop distributions. */
public final class Inputs {
    /** Immutable bundled role content is shared across rounds and included in setup hashes. */
    private static final String ROLE_SOURCE = resource("/roles.json").replace("\r\n", "\n").replace('\r', '\n');
    /** Parsing immutable role rules once avoids re-reading the catalog for every sample. */
    private static final io.github.unofficialret3.cssim.engine.ai.RoleCatalog ROLES =
            io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader.load(ROLE_SOURCE);
    private Inputs() { }

    /**
     * Loads a roster from disk, or a bundled default when path is blank.
     * @param path file path or blank
     * @param teamA whether to choose default team A instead of B
     * @return immutable roster
     * @throws IllegalArgumentException if JSON/schema is invalid
     * @throws UncheckedIOException if the file/resource cannot be read
     */
    public static Roster roster(String path, boolean teamA) {
        return parseRoster(path.isBlank() ? resource("/rosters/team_" + (teamA ? "a" : "b") + ".json") : read(path));
    }

    /**
     * Parses roster schemas 1 (legacy, neutral Composure) and 2 (explicit Composure).
     * @param json JSON document
     * @return validated roster in input order
     * @throws IllegalArgumentException if the document has missing, unknown or invalid fields
     * @throws NullPointerException if json is null
     */
    public static Roster parseRoster(String json) {
        Map<?, ?> root = object(JsonParser.parse(json), List.of("schemaVersion", "name", "players"), List.of("iglName"));
        int schema = integer(root, "schemaVersion");
        if (schema != 1 && schema != 2) throw new IllegalArgumentException("Unsupported roster schemaVersion");
        if (!(root.get("players") instanceof List<?> rows)) throw new IllegalArgumentException("players must be an array");
        List<Roster.Member> players = new ArrayList<>();
        for (Object row : rows) {
            Map<?, ?> member = object(row, List.of("name", "attributes"), List.of("disposition", "role", "zone", "iglProfile"));
            Map<?, ?> skills = object(member.get("attributes"), List.of("aim", "rifling", "awping", "reaction", "gameSense", "consistency", "communication"), schema == 1 ? List.of("discipline", "leadership") : List.of("discipline", "leadership", "composure"));
            if (schema == 2 && !skills.containsKey("composure")) throw new IllegalArgumentException("Schema 2 requires composure");
            players.add(new Roster.Member(string(member, "name"), new Attributes(number(skills, "aim"), number(skills, "rifling"),
                    number(skills, "awping"), number(skills, "reaction"), number(skills, "gameSense"), number(skills, "consistency"),
                    number(skills, "communication"), skills.containsKey("discipline") ? number(skills, "discipline") : 50,
                    skills.containsKey("leadership") ? number(skills, "leadership") : 50,
                    schema == 2 ? number(skills, "composure") : 50),
                    disposition(member), member.containsKey("role") ? string(member, "role") : "",
                    member.containsKey("zone") ? string(member, "zone") : "",
                    iglProfile(member)));
        }
        return new Roster(string(root, "name"), players, root.containsKey("iglName") ? string(root, "iglName") : "");
    }

    /**
     * Loads a map ID from resources or an explicit JSON path.
     * @param idOrPath bundled ID (arena_01) or filesystem path
     * @return immutable map
     * @throws IllegalArgumentException if map JSON is invalid
     * @throws UncheckedIOException if the file/resource cannot be read
     */
    public static GridMap map(String idOrPath) {
        return GridMapLoader.load(idOrPath.matches("[a-zA-Z0-9_]+") ? resource("/maps/" + idOrPath + ".json") : read(idOrPath));
    }

    /**
     * Loads the weapon snapshot from disk or the bundled default.
     * @param path file path or blank
     * @return immutable catalog
     * @throws IllegalArgumentException if weapon JSON is invalid
     * @throws UncheckedIOException if the file/resource cannot be read
     */
    public static WeaponCatalog weapons(String path) {
        return WeaponCatalogLoader.load(path.isBlank() ? resource("/weapons.json") : read(path));
    }

    /**
     * Loads F2's AI Consideration weights from disk or the bundled default.
     * @param path file path or blank
     * @return immutable weights
     * @throws IllegalArgumentException if the weights JSON is invalid
     * @throws UncheckedIOException if the file/resource cannot be read
     */
    public static AiWeights aiWeights(String path) {
        return AiWeightsLoader.load(path.isBlank() ? resource("/ai_weights.json") : read(path));
    }

    /** Bundled role source retains rule content with OS-independent line endings for fingerprints. */
    static String roleSource() { return ROLE_SOURCE; }

    /** Bundled role catalog, shared with any module that needs the same rules without
     *  loading a second, possibly-divergent copy (roadmap I, P8d's viewer consumer).
     * @return immutable bundled role catalog
     */
    public static io.github.unofficialret3.cssim.engine.ai.RoleCatalog roles() { return ROLES; }

    /** Optional disposition preserves legacy roster defaults. */
    private static Disposition disposition(Map<?, ?> member) {
        if (!member.containsKey("disposition")) return Disposition.NEUTRAL;
        var value = object(member.get("disposition"), List.of("aggression", "independence", "utilityFocus"));
        return new Disposition(number(value,"aggression"), number(value,"independence"), number(value,"utilityFocus"));
    }

    /** Optional IGL profile preserves legacy roster defaults (roadmap I, P5). */
    private static io.github.unofficialret3.cssim.engine.igl.IglProfile iglProfile(Map<?, ?> member) {
        if (!member.containsKey("iglProfile")) return io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL;
        var value = object(member.get("iglProfile"), List.of("tagPreferenceOrder", "riskTolerance", "adaptability"));
        if (!(value.get("tagPreferenceOrder") instanceof List<?> rawTags)) {
            throw new IllegalArgumentException("iglProfile.tagPreferenceOrder must be an array");
        }
        List<io.github.unofficialret3.cssim.engine.tactics.TacticArchetype> tags = new ArrayList<>();
        for (Object rawTag : rawTags) {
            if (!(rawTag instanceof String tagName)) throw new IllegalArgumentException("iglProfile.tagPreferenceOrder entries must be text");
            tags.add(io.github.unofficialret3.cssim.engine.tactics.TacticArchetype.valueOf(tagName));
        }
        return new io.github.unofficialret3.cssim.engine.igl.IglProfile(tags, number(value, "riskTolerance"), number(value, "adaptability"));
    }

    private static String read(String path) {
        try { return Files.readString(Path.of(path)); }
        catch (IOException error) { throw new UncheckedIOException("Cannot read " + path, error); }
    }

    private static String resource(String path) {
        try (var stream = Inputs.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing resource " + path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static Map<?, ?> object(Object value, List<String> fields) {
        return object(value, fields, List.of());
    }

    /** Strict optional fields allow older rosters without accepting misspellings. */
    private static Map<?, ?> object(Object value, List<String> fields, List<String> optional) {
        if (!(value instanceof Map<?, ?> map)) throw new IllegalArgumentException("Expected object with fields " + fields);
        for (Object key : map.keySet()) if (!fields.contains(key) && !optional.contains(key)) throw new IllegalArgumentException("Unknown field: " + key);
        for (String field : fields) if (!map.containsKey(field)) throw new IllegalArgumentException("Missing field: " + field);
        return map;
    }

    private static String string(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof String text)) throw new IllegalArgumentException(field + " must be text");
        return text;
    }

    private static double number(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double number) || !Double.isFinite(number))
            throw new IllegalArgumentException(field + " must be a finite number");
        return number;
    }

    private static int integer(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double number) || !Double.isFinite(number) || number != StrictMath.rint(number)
                || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) throw new IllegalArgumentException(field + " must be an integer");
        return number.intValue();
    }
}
