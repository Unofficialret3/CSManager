package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves Block I P5's RoundSetup/StandardRound wiring is live end-to-end, not just
 *  reachable at the TacticalAi constructor level (which P3/P4 already proved). */
class StandardRoundGameplanWiringTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup playerSetup(GridMap map, int id, Side side, String spawnZone) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        var position = map.cellCenter(cells.get((id - 1) % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, position, Attributes.AVERAGE, Disposition.NEUTRAL);
    }

    private static List<RoundSetup.PlayerSetup> tenPlayers(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(playerSetup(map, i, Side.T, "T_SPAWN"));
        for (int i = 6; i <= 10; i++) players.add(playerSetup(map, i, Side.CT, "CT_SPAWN"));
        return players;
    }

    private static double averageMidPresenceTicks(RoundSetup setup, long seedBase, int seeds) {
        long totalMidTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            var assembly = StandardRound.assemble(setup, seed);
            var simulator = new RoundSimulator(assembly.engine(), assembly.round(), assembly.map(),
                    List.of(new StaticSightBlocker(assembly.map())), dummyWeapon(), assembly.look());
            assembly.look().attachSimulator(simulator);
            assembly.tactical().attachSimulator(simulator);

            for (int tick = 0; tick < 200 && !assembly.round().isOver(); tick++) {
                simulator.advanceOneTick();
                for (var player : assembly.round().players()) {
                    if (player.side() != Side.T || !player.alive()) continue;
                    var cell = assembly.map().gridPositionOf(player.mover().position());
                    var zone = assembly.map().cellAt(cell.x(), cell.y()).zoneId();
                    if (zone != null && zone.equals(new ZoneId("MID"))) totalMidTicks++;
                }
            }
        }
        return totalMidTicks / (double) seeds;
    }

    @Test
    void aRoundSetupsGameplanZoneObjectivesReachTacticalAiThroughStandardRound() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p5-wiring", Map.of());
        List<RoundSetup.PlayerSetup> players = tenPlayers(map);

        RoundSetup withoutGameplan = new RoundSetup(map, dummyWeapon(), players, Map.of(), zeroWeights);
        Map<PlayerId, ZoneId> midForEveryT = Map.of(
                new PlayerId(1), new ZoneId("MID"), new PlayerId(2), new ZoneId("MID"),
                new PlayerId(3), new ZoneId("MID"), new PlayerId(4), new ZoneId("MID"),
                new PlayerId(5), new ZoneId("MID"));
        RoundSetup withGameplan = new RoundSetup(map, dummyWeapon(), players, Map.of(), zeroWeights, midForEveryT);

        double baselineMid = averageMidPresenceTicks(withoutGameplan, 100L, 10);
        double gameplanMid = averageMidPresenceTicks(withGameplan, 100L, 10);

        assertTrue(gameplanMid > baselineMid,
                () -> "expected the MID-bound RoundSetup (" + gameplanMid + " avg MID ticks) to exceed the baseline ("
                        + baselineMid + " avg MID ticks)");
    }

    @Test
    void theCompatibilityConstructorDefaultsGameplanZoneObjectivesToEmpty() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p5-wiring-compat", Map.of());
        RoundSetup setup = new RoundSetup(map, dummyWeapon(), tenPlayers(map), Map.of(), zeroWeights);

        assertTrue(setup.gameplanZoneObjectives().isEmpty());
    }
}
