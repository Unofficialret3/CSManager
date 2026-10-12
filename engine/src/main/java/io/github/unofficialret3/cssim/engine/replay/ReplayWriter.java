package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Decision;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Encodes a round-aware engine's replay data — {@link RoundSetup}, seed, and journal
 * — as JSON (roadmap I, P8c): shared content (map, weapon, role catalog, ai weights)
 * is referenced by id/revision, never re-embedded ("a hash alone cannot reconstruct a
 * replay... retain the original files", {@code batch.Scenario#fingerprint}'s own
 * governing principle, applied here too). Genuinely per-round data — players, role
 * and gameplan assignments, the journal itself — is fully embedded. Neutral knowledge
 * retains schema 3 bytes; schema 4 embeds the exact nonneutral knowledge snapshot.
 */
public final class ReplayWriter {

    private static final int SCHEMA_VERSION = 3;

    private ReplayWriter() {
    }

    /**
     * Encodes a replay as JSON text.
     *
     * @param roundSetup          this round's construction input
     * @param seed                the match seed
     * @param journal             the committed decisions, in commit order (typically
     *                            {@code engine.journal()})
     * @param roleCatalogRevision the live {@code RoleCatalog} this round was built
     *                            against, for staleness detection on reload
     * @param aiWeightsRevision   the live {@code AiWeights} this round was built
     *                            against, for staleness detection on reload
     * @param weaponRevision      the live {@code WeaponCatalog} this round's weapon was
     *                            resolved against, for staleness detection on reload
     * @return the encoded replay
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  journal}, is null
     * @throws IllegalArgumentException if {@code journal} contains a {@code Decision}
     *                                  that isn't {@code Acknowledge} or {@code
     *                                  GameplanChoice} (a future-proofing check against
     *                                  {@code Decision}'s sealed {@code permits} clause)
     */
    public static String write(RoundSetup roundSetup, long seed, List<AcceptedInput> journal,
            String roleCatalogRevision, String aiWeightsRevision, String weaponRevision) {
        Objects.requireNonNull(roundSetup, "roundSetup");
        Objects.requireNonNull(journal, "journal");
        Objects.requireNonNull(roleCatalogRevision, "roleCatalogRevision");
        Objects.requireNonNull(aiWeightsRevision, "aiWeightsRevision");
        Objects.requireNonNull(weaponRevision, "weaponRevision");

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", roundSetup.mapKnowledge().isNeutral() ? SCHEMA_VERSION : 4);
        root.put("contentHash", RoundContent.hash(roundSetup));
        if (!roundSetup.mapKnowledge().isNeutral()) root.put("mapKnowledge", MapKnowledgeJson.encode(roundSetup.mapKnowledge()));
        root.put("policy", io.github.unofficialret3.cssim.engine.ai.TacticalAi.PRESSURE_POLICY);
        root.put("tactics", io.github.unofficialret3.cssim.engine.tactics.TacticsJson.encode(roundSetup.tactics()));
        root.put("seed", Long.toString(seed));
        root.put("mapId", roundSetup.map().mapId().value());
        root.put("weaponId", roundSetup.weapon().id());
        root.put("roleCatalogRevision", roleCatalogRevision);
        root.put("aiWeightsRevision", aiWeightsRevision);
        root.put("weaponRevision", weaponRevision);
        root.put("players", players(roundSetup));
        root.put("roleAssignments", roleAssignments(roundSetup));
        root.put("gameplanZoneObjectives", zoneObjectives(roundSetup.gameplanZoneObjectives()));
        root.put("journal", journal(journal));
        return JsonWriter.write(root);
    }

    /**
     * Writes {@link #write(RoundSetup, long, List, String, String, String)}'s output to
     * a file.
     *
     * @param file                the file to write the encoded replay to
     * @param roundSetup          this round's construction input
     * @param seed                the match seed
     * @param journal             the committed decisions, in commit order (typically
     *                            {@code engine.journal()})
     * @param roleCatalogRevision the live {@code RoleCatalog} this round was built
     *                            against, for staleness detection on reload
     * @param aiWeightsRevision   the live {@code AiWeights} this round was built
     *                            against, for staleness detection on reload
     * @param weaponRevision      the live {@code WeaponCatalog} this round's weapon was
     *                            resolved against, for staleness detection on reload
     * @throws UncheckedIOException if the file cannot be written
     */
    public static void write(Path file, RoundSetup roundSetup, long seed, List<AcceptedInput> journal,
            String roleCatalogRevision, String aiWeightsRevision, String weaponRevision) {
        Objects.requireNonNull(file, "file");
        String json = write(roundSetup, seed, journal, roleCatalogRevision, aiWeightsRevision, weaponRevision);
        try {
            Files.writeString(file, json);
        } catch (IOException error) {
            throw new UncheckedIOException("failed to write replay file: " + file, error);
        }
    }

    private static List<Object> players(RoundSetup roundSetup) {
        List<Object> result = new ArrayList<>();
        for (RoundSetup.PlayerSetup player : roundSetup.players()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", player.id().value());
            entry.put("side", player.side().name());
            entry.put("spawnX", player.spawn().x());
            entry.put("spawnY", player.spawn().y());
            entry.put("attributes", attributes(player.attributes()));
            entry.put("disposition", disposition(player.disposition()));
            entry.put("designatedIgl", player.isDesignatedIgl());
            result.add(entry);
        }
        return result;
    }

    private static Map<String, Object> attributes(Attributes attributes) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("aim", attributes.aim());
        result.put("rifling", attributes.rifling());
        result.put("awping", attributes.awping());
        result.put("reaction", attributes.reaction());
        result.put("gameSense", attributes.gameSense());
        result.put("consistency", attributes.consistency());
        result.put("communication", attributes.communication());
        result.put("discipline", attributes.discipline());
        result.put("leadership", attributes.leadership());
        result.put("composure", attributes.composure());
        return result;
    }

    private static Map<String, Object> disposition(Disposition disposition) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("aggression", disposition.aggression());
        result.put("independence", disposition.independence());
        result.put("utilityFocus", disposition.utilityFocus());
        return result;
    }

    private static List<Object> roleAssignments(RoundSetup roundSetup) {
        List<Map.Entry<PlayerId, RoleAssignment>> sorted =
                new ArrayList<>(roundSetup.roleAssignments().entrySet());
        sorted.sort(Comparator.comparingInt(entry -> entry.getKey().value()));

        List<Object> result = new ArrayList<>();
        for (var entry : sorted) {
            var assignment = entry.getValue();
            Map<String, Object> encoded = new LinkedHashMap<>();
            encoded.put("playerId", entry.getKey().value());
            encoded.put("role", assignment.role().name());
            assignment.zone().ifPresent(zone -> encoded.put("zone", zone.value()));
            result.add(encoded);
        }
        return result;
    }

    private static List<Object> zoneObjectives(Map<PlayerId, ZoneId> objectives) {
        List<Map.Entry<PlayerId, ZoneId>> sorted = new ArrayList<>(objectives.entrySet());
        sorted.sort(Comparator.comparingInt(entry -> entry.getKey().value()));

        List<Object> result = new ArrayList<>();
        for (Map.Entry<PlayerId, ZoneId> entry : sorted) {
            Map<String, Object> encoded = new LinkedHashMap<>();
            encoded.put("playerId", entry.getKey().value());
            encoded.put("zone", entry.getValue().value());
            result.add(encoded);
        }
        return result;
    }

    private static List<Object> journal(List<AcceptedInput> journal) {
        List<Object> result = new ArrayList<>();
        for (AcceptedInput input : journal) {
            Objects.requireNonNull(input, "journal entry");
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("roundIndex", input.roundIndex());
            entry.put("side", input.side().name());
            entry.put("decision", decision(input.decision()));
            result.add(entry);
        }
        return result;
    }

    private static Map<String, Object> decision(Decision decision) {
        Map<String, Object> encoded = new LinkedHashMap<>();
        if (decision instanceof Acknowledge) {
            encoded.put("type", "Acknowledge");
        } else if (decision instanceof GameplanChoice choice) {
            encoded.put("type", "GameplanChoice");
            encoded.put("planId", choice.planId());
            encoded.put("zoneObjectives", zoneObjectives(choice.zoneObjectives()));
        } else {
            throw new IllegalArgumentException("unsupported Decision type: " + decision.getClass());
        }
        return encoded;
    }
}
