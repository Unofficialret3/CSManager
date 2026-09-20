package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.Role;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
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
        String json = ReplayWriter.write(roundSetup(map), 42L, journal(), "roles-rev", "weights-rev");

        Object parsed = JsonParser.parse(json);
        assertTrue(parsed instanceof Map<?, ?>);
        Map<?, ?> root = (Map<?, ?>) parsed;
        assertEquals(1.0, root.get("schemaVersion"));
        assertEquals(42.0, root.get("seed"));
        assertEquals("arena_01", root.get("mapId"));
        assertEquals("test_weapon", root.get("weaponId"));
        assertEquals("roles-rev", root.get("roleCatalogRevision"));
        assertEquals("weights-rev", root.get("aiWeightsRevision"));
        assertTrue(root.get("players") instanceof List<?>);
        assertTrue(root.get("roleAssignments") instanceof List<?>);
        assertTrue(root.get("gameplanZoneObjectives") instanceof List<?>);
        assertTrue(root.get("journal") instanceof List<?>);
    }

    @Test
    void playersArrayHasTenEntriesInOriginalOrder() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w");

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
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "r", "w");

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

        ReplayWriter.write(file, roundSetup(map), 7L, journal(), "r", "w");

        String written = Files.readString(file);
        String direct = ReplayWriter.write(roundSetup(map), 7L, journal(), "r", "w");
        assertEquals(direct, written);
    }
}
