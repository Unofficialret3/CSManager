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
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReplayLoaderTest {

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

    private static RoleCatalog roleCatalog() {
        return new RoleCatalog("roles-rev", Map.of(
                "Anchor", new Role("Anchor", List.of()),
                "Support", new Role("Support", List.of())));
    }

    private static AiWeights aiWeights() {
        return new AiWeights("weights-rev", Map.of());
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
        return new RoundSetup(map, weapon(), players, roleAssignments, aiWeights(), gameplanZoneObjectives);
    }

    private static List<AcceptedInput> journal() {
        return List.of(
                new AcceptedInput(0, Side.T, new Acknowledge()),
                new AcceptedInput(0, Side.CT, new GameplanChoice(Map.of(new PlayerId(6), new ZoneId("MID")))));
    }

    @Test
    void roundTripsRoundSetupSeedAndJournal() {
        GridMap map = arena01();
        RoundSetup original = roundSetup(map);
        String json = ReplayWriter.write(original, 42L, journal(), "roles-rev", "weights-rev", "wcat-rev");

        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights());

        assertEquals(42L, loaded.seed());
        assertEquals(original.players().size(), loaded.roundSetup().players().size());
        assertEquals(original.gameplanZoneObjectives(), loaded.roundSetup().gameplanZoneObjectives());
        assertEquals(journal(), loaded.journal());
    }

    @Test
    void roleAssignmentsRoundTripCorrectly() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wcat-rev");

        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights());

        RoleAssignment anchorAssignment = loaded.roundSetup().roleAssignments().get(new PlayerId(1));
        assertEquals("Anchor", anchorAssignment.role().name());
        assertEquals(Optional.of(new ZoneId("A_SITE")), anchorAssignment.zone());
        RoleAssignment supportAssignment = loaded.roundSetup().roleAssignments().get(new PlayerId(6));
        assertEquals("Support", supportAssignment.role().name());
        assertEquals(Optional.empty(), supportAssignment.zone());
    }

    @Test
    void rejectsAnUnsupportedSchemaVersion() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wcat-rev")
                .replaceFirst("\"schemaVersion\":3", "\"schemaVersion\":99");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedMapId() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wcat-rev")
                .replaceFirst("\"mapId\":\"arena_01\"", "\"mapId\":\"some_other_map\"");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAnUnresolvableWeaponId() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wcat-rev")
                .replaceFirst("\"weaponId\":\"test_weapon\"", "\"weaponId\":\"no_such_weapon\"");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedRoleCatalogRevision() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "wrong-roles-rev", "weights-rev", "wcat-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedAiWeightsRevision() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "wrong-weights-rev", "wcat-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAMismatchedWeaponRevision() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wrong-wcat-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAnUnknownDecisionType() {
        GridMap map = arena01();
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wcat-rev")
                .replaceFirst("\"type\":\"Acknowledge\"", "\"type\":\"SomethingElse\"");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), roleCatalog(), aiWeights()));
    }

    @Test
    void rejectsAnUnresolvableRoleName() {
        GridMap map = arena01();
        RoleCatalog missingAnchor = new RoleCatalog("roles-rev", Map.of("Support", new Role("Support", List.of())));
        String json = ReplayWriter.write(roundSetup(map), 1L, journal(), "roles-rev", "weights-rev", "wcat-rev");

        assertThrows(IllegalArgumentException.class,
                () -> ReplayLoader.load(json, map, weaponCatalog(), missingAnchor, aiWeights()));
    }
}
