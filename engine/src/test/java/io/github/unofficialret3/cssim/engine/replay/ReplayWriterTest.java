package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.Role;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReplayWriterTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static WeaponCatalog weaponCatalog() {
        return new WeaponCatalog("wcat-rev", List.of(weapon()));
    }

    private static RoundSetup.PlayerSetup player(int id, Side side) {
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, new Position(id * 10.0, 0),
                Attributes.AVERAGE, Disposition.NEUTRAL, false);
    }

    private static RoundSetup roundSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT));
        Map<PlayerId, RoleAssignment> roleAssignments = Map.of(
                new PlayerId(1), RoleAssignment.pinnedTo(new Role("Anchor", List.of()), new ZoneId("A_SITE")),
                new PlayerId(6), new RoleAssignment(new Role("Support", List.of()), Optional.empty()));
        Map<PlayerId, ZoneId> gameplanZoneObjectives = Map.of(new PlayerId(2), new ZoneId("MID"));
        return new RoundSetup(map, weapon(), players, roleAssignments,
                new io.github.unofficialret3.cssim.engine.ai.AiWeights("test-rev", Map.of()), gameplanZoneObjectives);
    }

    private static List<AcceptedInput> journal() {
        return List.of(
                new AcceptedInput(0, Side.T, new Acknowledge()),
                new AcceptedInput(0, Side.CT, new GameplanChoice(Map.of(new PlayerId(6), new ZoneId("MID")))));
    }

    @Test
    void writesValidJsonWithAllExpectedTopLevelFields() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 42L, journal(), "roles-rev", "weights-rev", "wcat-rev");

        Object parsed = JsonParser.parse(json);
        assertTrue(parsed instanceof Map<?, ?>);
        Map<?, ?> root = (Map<?, ?>) parsed;
        assertEquals(2.0, root.get("schemaVersion"));
        assertEquals("42", root.get("seed"));
        assertEquals("arena_01", root.get("mapId"));
        assertEquals("test_weapon", root.get("weaponId"));
        assertEquals("roles-rev", root.get("roleCatalogRevision"));
        assertEquals("weights-rev", root.get("aiWeightsRevision"));
        assertEquals("wcat-rev", root.get("weaponRevision"));
        assertTrue(root.get("players") instanceof List<?>);
        assertTrue(root.get("roleAssignments") instanceof List<?>);
        assertTrue(root.get("gameplanZoneObjectives") instanceof List<?>);
        assertTrue(root.get("journal") instanceof List<?>);
    }

    @Test
    void playersArrayHasTenEntriesInOriginalOrder() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w", "x");

        Map<?, ?> root = (Map<?, ?>) JsonParser.parse(json);
        List<?> players = (List<?>) root.get("players");
        assertEquals(10, players.size());
        assertEquals(1.0, ((Map<?, ?>) players.get(0)).get("id"));
        assertEquals("T", ((Map<?, ?>) players.get(0)).get("side"));
        assertEquals(10.0, ((Map<?, ?>) players.get(0)).get("spawnX"));
    }

    @Test
    void journalEntriesEncodeBothDecisionTypes() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w", "x");

        Map<?, ?> root = (Map<?, ?>) JsonParser.parse(json);
        List<?> journalArray = (List<?>) root.get("journal");
        assertEquals(2, journalArray.size());
        Map<?, ?> ackEntry = (Map<?, ?>) journalArray.get(0);
        assertEquals("Acknowledge", ((Map<?, ?>) ackEntry.get("decision")).get("type"));
        Map<?, ?> choiceEntry = (Map<?, ?>) journalArray.get(1);
        Map<?, ?> choiceDecision = (Map<?, ?>) choiceEntry.get("decision");
        assertEquals("GameplanChoice", choiceDecision.get("type"));
        assertTrue(choiceDecision.get("zoneObjectives") instanceof List<?>);
    }

    @Test
    void pathOverloadWritesTheSameContentToDisk(@TempDir Path dir) throws Exception {
        GridMap map = arena01();
        Path file = dir.resolve("replay.json");

        ReplayWriter.write(file, roundSetup(map), 7L, journal(), "r", "w", "x");

        String written = Files.readString(file);
        String direct = ReplayWriter.write(roundSetup(map), 7L, journal(), "r", "w", "x");
        assertEquals(direct, written);
    }

    @Test
    void seedAbove2Pow53RoundTripsExactlyThroughWriterAndLoader() {
        GridMap map = arena01();
        long largeSeed = 9007199254740993L; // 2^53 + 1: not exactly representable as a double
        String json = ReplayWriter.write(roundSetup(map), largeSeed, journal(), "roles-rev", "weights-rev", "wcat-rev");

        RoleCatalog roles = new RoleCatalog("roles-rev", Map.of(
                "Anchor", new Role("Anchor", List.of()),
                "Support", new Role("Support", List.of())));
        AiWeights aiWeights = new AiWeights("weights-rev", Map.of());
        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(json, map, weaponCatalog(), roles, aiWeights);

        assertEquals(largeSeed, loaded.seed());
    }

    @Test
    void zoneObjectivesAndRoleAssignmentsAreEmittedSortedByPlayerIdRegardlessOfMapInsertionOrder() {
        GridMap map = arena01();
        // Map.of's own iteration order is JVM-salted per run and unrelated to insertion
        // order; keys are deliberately given in descending numeric order here so a
        // pass-through-insertion-order bug would very likely show up as non-ascending.
        Map<PlayerId, ZoneId> gameplanZoneObjectives = Map.of(
                new PlayerId(9), new ZoneId("A_SITE"),
                new PlayerId(3), new ZoneId("MID"),
                new PlayerId(7), new ZoneId("B_SITE"));
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT));
        Map<PlayerId, RoleAssignment> roleAssignments = Map.of(
                new PlayerId(9), RoleAssignment.pinnedTo(new Role("Anchor", List.of()), new ZoneId("A_SITE")),
                new PlayerId(3), new RoleAssignment(new Role("Support", List.of()), Optional.empty()),
                new PlayerId(7), new RoleAssignment(new Role("Support", List.of()), Optional.empty()));
        RoundSetup setup = new RoundSetup(map, weapon(), players, roleAssignments,
                new io.github.unofficialret3.cssim.engine.ai.AiWeights("test-rev", Map.of()), gameplanZoneObjectives);

        String json = ReplayWriter.write(setup, 1L, journal(), "r", "w", "x");
        Map<?, ?> root = (Map<?, ?>) JsonParser.parse(json);

        List<?> zoneObjectivesArray = (List<?>) root.get("gameplanZoneObjectives");
        List<Double> zoneObjectivePlayerIds = zoneObjectivesArray.stream()
                .map(entry -> (Double) ((Map<?, ?>) entry).get("playerId")).toList();
        assertEquals(List.of(3.0, 7.0, 9.0), zoneObjectivePlayerIds);

        List<?> roleAssignmentsArray = (List<?>) root.get("roleAssignments");
        List<Double> roleAssignmentPlayerIds = roleAssignmentsArray.stream()
                .map(entry -> (Double) ((Map<?, ?>) entry).get("playerId")).toList();
        assertEquals(List.of(3.0, 7.0, 9.0), roleAssignmentPlayerIds);
    }

    @Test
    void repeatedWritesOfTheSameLogicalReplayAreByteIdentical() {
        GridMap map = arena01();
        String first = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w", "x");
        String second = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w", "x");
        assertEquals(first, second);
    }

    @Test
    void roleAssignmentForAPlayerNotInPlayersListIsNotSilentlyDropped() {
        GridMap map = arena01();
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT));
        // PlayerId(99) is not present in players() - RoundSetup's own constructor does
        // not forbid this.
        Map<PlayerId, RoleAssignment> roleAssignments = Map.of(
                new PlayerId(99), RoleAssignment.pinnedTo(new Role("Anchor", List.of()), new ZoneId("A_SITE")));
        RoundSetup setup = new RoundSetup(map, weapon(), players, roleAssignments,
                new io.github.unofficialret3.cssim.engine.ai.AiWeights("test-rev", Map.of()), Map.of());

        String json = ReplayWriter.write(setup, 1L, journal(), "r", "w", "x");
        Map<?, ?> root = (Map<?, ?>) JsonParser.parse(json);
        List<?> roleAssignmentsArray = (List<?>) root.get("roleAssignments");

        assertEquals(1, roleAssignmentsArray.size());
        assertEquals(99.0, ((Map<?, ?>) roleAssignmentsArray.get(0)).get("playerId"));
    }
}
