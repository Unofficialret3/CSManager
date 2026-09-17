package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StandardRoundTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup standardSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T,
                    map.cellCenter(tSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT,
                    map.cellCenter(ctSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return new RoundSetup(map, weapon(), players, Map.of(), new AiWeights("test-standard-round", Map.of()));
    }

    @Test
    void assemblesTenPlayersFiveASideWithTheFirstTCarryingTheBomb() {
        GridMap map = arena01();
        StandardRound.Assembly assembly = StandardRound.assemble(standardSetup(map), 42L);

        assertEquals(10, assembly.round().players().size());
        assertEquals(5, assembly.round().livingPlayers(Side.T).size());
        assertEquals(5, assembly.round().livingPlayers(Side.CT).size());
        assertTrue(assembly.round().bomb().state() instanceof Carried carried
                && carried.carrierId().equals(new PlayerId(1)));
        assertEquals(0, assembly.engine().state().tickIndex());
    }

    @Test
    void assembledRoundRunsRealTicksThroughTheAttachedDriverAndSimulator() {
        GridMap map = arena01();
        StandardRound.Assembly assembly = StandardRound.assemble(standardSetup(map), 42L);

        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        RoundSimulator simulator = new RoundSimulator(assembly.engine(), assembly.round(), assembly.map(),
                blockers, assembly.weapon(), assembly.look());
        assembly.look().attachSimulator(simulator);
        assembly.tactical().attachSimulator(simulator);

        for (int i = 0; i < 10; i++) {
            simulator.advanceOneTick();
        }

        assertEquals(10, assembly.engine().state().tickIndex());
        assertFalse(assembly.engine().state().eventStream().events().isEmpty());
    }

    @Test
    void rejectsNullSetup() {
        assertThrows(NullPointerException.class, () -> StandardRound.assemble(null, 42L));
    }
}
