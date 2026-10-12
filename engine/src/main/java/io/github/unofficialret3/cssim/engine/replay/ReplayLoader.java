package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Decision;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Decodes a {@link ReplayWriter}-produced replay, resolving referenced content
 * against caller-supplied, already-loaded catalogs (roadmap I, P8c) — mirroring
 * {@code GameplanLoader}'s own caller-supplies-the-map dependency-injection style.
 */
public final class ReplayLoader {

    private static final int SCHEMA_VERSION = 3;

    private ReplayLoader() {
    }

    /**
     * A reconstructed replay: everything needed to replay a round through a fresh
     * round-aware {@code Engine}, except the initial {@code MatchStart} step, which is
     * not part of the recorded journal and must be resolved out-of-band by the caller
     * first — {@code engine.advanceToNextDecisionPoint()} then {@code
     * engine.submit(new Acknowledge())} — before replaying this record's {@code
     * journal} entries (see {@code ReplayRoundTripTest} for the established pattern).
     *
     * @param roundSetup the reconstructed round input
     * @param seed       the match seed
     * @param journal    the committed decisions, in commit order
     */
    public record LoadedReplay(RoundSetup roundSetup, long seed, List<AcceptedInput> journal) {

        /**
         * Validates a loaded replay.
         *
         * @throws NullPointerException if {@code roundSetup} or {@code journal}, or
         *                              any element of {@code journal}, is null
         */
        public LoadedReplay {
            Objects.requireNonNull(roundSetup, "roundSetup");
            Objects.requireNonNull(journal, "journal");
            journal = List.copyOf(journal);
        }
    }

    /**
     * Decodes and reconstructs a replay. Schema 3 reconstructs neutral knowledge;
     * schema 4 requires a complete recorded knowledge payload.
     *
     * @param json      the replay JSON text
     * @param map       the map this replay must be for
     * @param weapons   the weapon catalog to resolve {@code weaponId} against, and
     *                  whose {@code revision} must match the replay's recorded
     *                  {@code weaponRevision}
     * @param roles     the role catalog to resolve each role name against, and
     *                  whose {@code revision} must match the replay's recorded
     *                  {@code roleCatalogRevision}
     * @param aiWeights the ai weights whose {@code revision} must match the
     *                  replay's recorded {@code aiWeightsRevision}
     * @return the reconstructed setup, seed, and journal
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException for malformed JSON, an unsupported {@code
     *                                  schemaVersion}, a {@code mapId} not matching
     *                                  {@code map.mapId()}, an unresolvable {@code
     *                                  weaponId} or role name, a {@code
     *                                  weaponRevision}/{@code roleCatalogRevision}/
     *                                  {@code aiWeightsRevision} mismatch, or an
     *                                  unrecognized {@code Decision} type
     */
    public static LoadedReplay load(String json, GridMap map, WeaponCatalog weapons,
            RoleCatalog roles, AiWeights aiWeights) {
        Objects.requireNonNull(json, "json");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(weapons, "weapons");
        Objects.requireNonNull(roles, "roles");
        Objects.requireNonNull(aiWeights, "aiWeights");

        Map<?, ?> root = object(JsonParser.parse(json), "root");
        int version = integer(root, "schemaVersion");
        if (version != SCHEMA_VERSION && version != 4) {
            throw new IllegalArgumentException("Unsupported replay schemaVersion; expected 3 or 4. Replay older files with their pinned pre-J09 engine; they are not silently migrated.");
        }
        List<String> names = new ArrayList<>(List.of("schemaVersion", "contentHash", "policy", "tactics", "seed",
                "mapId", "weaponId", "roleCatalogRevision", "aiWeightsRevision", "weaponRevision",
                "players", "roleAssignments", "gameplanZoneObjectives", "journal"));
        if (version == 4) names.add("mapKnowledge");
        if (root.size() != names.size() || !root.keySet().containsAll(names))
            throw new IllegalArgumentException("Unexpected replay fields for schema " + version);
        if (!string(root,"policy").equals(io.github.unofficialret3.cssim.engine.ai.TacticalAi.PRESSURE_POLICY)) throw new IllegalArgumentException("Incompatible replay policy");
        MapId mapId = new MapId(string(root, "mapId"));
        if (!mapId.equals(map.mapId())) {
            throw new IllegalArgumentException("replay mapId " + mapId + " does not match loaded map " + map.mapId());
        }
        WeaponDefinition weapon = weapons.require(string(root, "weaponId"));
        String weaponRevision = string(root, "weaponRevision");
        if (!weaponRevision.equals(weapons.revision())) {
            throw new IllegalArgumentException("replay weaponRevision " + weaponRevision
                    + " does not match the supplied WeaponCatalog's revision " + weapons.revision());
        }
        String roleCatalogRevision = string(root, "roleCatalogRevision");
        if (!roleCatalogRevision.equals(roles.revision())) {
            throw new IllegalArgumentException("replay roleCatalogRevision " + roleCatalogRevision
                    + " does not match the supplied RoleCatalog's revision " + roles.revision());
        }
        String aiWeightsRevision = string(root, "aiWeightsRevision");
        if (!aiWeightsRevision.equals(aiWeights.revision())) {
            throw new IllegalArgumentException("replay aiWeightsRevision " + aiWeightsRevision
                    + " does not match the supplied AiWeights' revision " + aiWeights.revision());
        }
        long seed = Long.parseLong(string(root, "seed"));

        List<RoundSetup.PlayerSetup> players = players(array(root.get("players"), "players"));
        Map<PlayerId, RoleAssignment> roleAssignments =
                roleAssignments(array(root.get("roleAssignments"), "roleAssignments"), roles);
        Map<PlayerId, ZoneId> gameplanZoneObjectives =
                zoneObjectives(array(root.get("gameplanZoneObjectives"), "gameplanZoneObjectives"));
        List<AcceptedInput> journal = journal(array(root.get("journal"), "journal"));

        RoundSetup roundSetup = new RoundSetup(map, weapon, players, roleAssignments, aiWeights, gameplanZoneObjectives, io.github.unofficialret3.cssim.engine.tactics.TacticsJson.decode(root.get("tactics"),map,roles));
        if (version == 4) roundSetup = roundSetup.withMapKnowledge(MapKnowledgeJson.decode(root.get("mapKnowledge")));
        if (!RoundContent.hash(roundSetup).equals(string(root,"contentHash"))) throw new IllegalArgumentException("Replay content differs from the recorded snapshot");
        return new LoadedReplay(roundSetup, seed, journal);
    }

    /**
     * Reads the file, then delegates to {@link #load(String, GridMap, WeaponCatalog,
     * RoleCatalog, AiWeights)}.
     *
     * @param file      the replay JSON file to read
     * @param map       the map this replay must be for
     * @param weapons   the weapon catalog to resolve {@code weaponId} against, and
     *                  whose {@code revision} must match the replay's recorded
     *                  {@code weaponRevision}
     * @param roles     the role catalog to resolve each role name against, and
     *                  whose {@code revision} must match the replay's recorded
     *                  {@code roleCatalogRevision}
     * @param aiWeights the ai weights whose {@code revision} must match the
     *                  replay's recorded {@code aiWeightsRevision}
     * @return the reconstructed setup, seed, and journal
     * @throws UncheckedIOException if the file cannot be read
     */
    public static LoadedReplay load(Path file, GridMap map, WeaponCatalog weapons,
            RoleCatalog roles, AiWeights aiWeights) {
        Objects.requireNonNull(file, "file");
        String json;
        try {
            json = Files.readString(file);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read replay file: " + file, error);
        }
        return load(json, map, weapons, roles, aiWeights);
    }

    private static List<RoundSetup.PlayerSetup> players(List<?> playersArray) {
        List<RoundSetup.PlayerSetup> result = new ArrayList<>();
        for (Object value : playersArray) {
            Map<?, ?> playerObject = object(value, "players[]");
            PlayerId id = new PlayerId(integer(playerObject, "id"));
            Side side = side(string(playerObject, "side"));
            Position spawn = new Position(number(playerObject, "spawnX"), number(playerObject, "spawnY"));
            Attributes attributes = attributes(object(playerObject.get("attributes"), "players[].attributes"));
            Disposition disposition = disposition(object(playerObject.get("disposition"), "players[].disposition"));
            boolean designatedIgl = bool(playerObject, "designatedIgl");
            result.add(new RoundSetup.PlayerSetup(id, side, spawn, attributes, disposition, designatedIgl));
        }
        return result;
    }

    private static Attributes attributes(Map<?, ?> attributesObject) {
        return new Attributes(
                number(attributesObject, "aim"), number(attributesObject, "rifling"),
                number(attributesObject, "awping"), number(attributesObject, "reaction"),
                number(attributesObject, "gameSense"), number(attributesObject, "consistency"),
                number(attributesObject, "communication"), number(attributesObject, "discipline"),
                number(attributesObject, "leadership"), number(attributesObject, "composure"));
    }

    private static Disposition disposition(Map<?, ?> dispositionObject) {
        return new Disposition(
                number(dispositionObject, "aggression"), number(dispositionObject, "independence"),
                number(dispositionObject, "utilityFocus"));
    }

    private static Map<PlayerId, RoleAssignment> roleAssignments(List<?> array, RoleCatalog roles) {
        Map<PlayerId, RoleAssignment> result = new LinkedHashMap<>();
        for (Object value : array) {
            Map<?, ?> entry = object(value, "roleAssignments[]");
            PlayerId playerId = new PlayerId(integer(entry, "playerId"));
            var role = roles.require(string(entry, "role"));
            Optional<ZoneId> zone = entry.containsKey("zone")
                    ? Optional.of(new ZoneId(string(entry, "zone")))
                    : Optional.empty();
            result.put(playerId, new RoleAssignment(role, zone));
        }
        return result;
    }

    private static Map<PlayerId, ZoneId> zoneObjectives(List<?> array) {
        Map<PlayerId, ZoneId> result = new LinkedHashMap<>();
        for (Object value : array) {
            Map<?, ?> entry = object(value, "zoneObjectives[]");
            result.put(new PlayerId(integer(entry, "playerId")), new ZoneId(string(entry, "zone")));
        }
        return result;
    }

    private static List<AcceptedInput> journal(List<?> array) {
        List<AcceptedInput> result = new ArrayList<>();
        for (Object value : array) {
            Map<?, ?> entry = object(value, "journal[]");
            int roundIndex = integer(entry, "roundIndex");
            Side side = side(string(entry, "side"));
            Decision decision = decision(object(entry.get("decision"), "journal[].decision"));
            result.add(new AcceptedInput(roundIndex, side, decision));
        }
        return result;
    }

    private static Decision decision(Map<?, ?> decisionObject) {
        String type = string(decisionObject, "type");
        return switch (type) {
            case "Acknowledge" -> new Acknowledge();
            case "GameplanChoice" -> new GameplanChoice(
                    zoneObjectives(array(decisionObject.get("zoneObjectives"), "decision.zoneObjectives")), string(decisionObject,"planId"));
            default -> throw new IllegalArgumentException("unknown Decision type: " + type);
        };
    }

    private static Side side(String value) {
        try {
            return Side.valueOf(value);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException("unknown side: " + value);
        }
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

    private static String string(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof String text)) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return text;
    }

    private static double number(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double value) || !Double.isFinite(value)) {
            throw new IllegalArgumentException(field + " must be a finite number");
        }
        return value;
    }

    private static int integer(Map<?, ?> map, String field) {
        double value = number(map, field);
        if (value != Math.rint(value)) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return (int) value;
    }

    private static boolean bool(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Boolean value)) {
            throw new IllegalArgumentException(field + " must be a boolean");
        }
        return value;
    }
}
