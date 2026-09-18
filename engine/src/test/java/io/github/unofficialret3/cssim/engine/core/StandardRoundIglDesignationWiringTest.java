package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves Block I P7's isDesignatedIgl flag reaches a live Player through
 *  StandardRound.assemble, not just the RoundSetup.PlayerSetup level. */
class StandardRoundIglDesignationWiringTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup playerSetup(GridMap map, int id, Side side, String spawnZone,
            boolean isDesignatedIgl) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        var position = map.cellCenter(cells.get((id - 1) % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, position, Attributes.AVERAGE, Disposition.NEUTRAL,
                isDesignatedIgl);
    }

    @Test
    void theDesignatedIglSpecReachesTheAssembledPlayer() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p7-wiring", Map.of());
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        players.add(playerSetup(map, 1, Side.T, "T_SPAWN", true));
        for (int i = 2; i <= 5; i++) players.add(playerSetup(map, i, Side.T, "T_SPAWN", false));
        for (int i = 6; i <= 10; i++) players.add(playerSetup(map, i, Side.CT, "CT_SPAWN", false));
        RoundSetup setup = new RoundSetup(map, dummyWeapon(), players, Map.of(), zeroWeights);

        var assembly = StandardRound.assemble(setup, 100L);

        for (Player player : assembly.round().players()) {
            if (player.id().equals(new PlayerId(1))) {
                assertTrue(player.isDesignatedIgl());
            } else {
                assertFalse(player.isDesignatedIgl(),
                        () -> player.id() + " was not marked as the designated IGL in the setup");
            }
        }
    }
}
