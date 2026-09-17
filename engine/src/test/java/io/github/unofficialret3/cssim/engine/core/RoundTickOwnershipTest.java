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

import static org.junit.jupiter.api.Assertions.*;

class RoundTickOwnershipTest {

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
        return new RoundSetup(map, weapon(), players, Map.of(), new AiWeights("test-tick-ownership", Map.of()));
    }

    private static Engine readyToRunEngine(RoundSetup setup, long seed) {
        Engine engine = new Engine(setup, seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new DummyController().decide(roundStart));
        engine.submit(Side.CT, new DummyController().decide(roundStart));
        return engine;
    }

    @Test
    void advanceOneTickIsForbiddenWhileAwaitingRoundDecisions() {
        Engine engine = new Engine(standardSetup(arena01()), 42L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        engine.advanceToNextDecisionPoint(); // RoundStart now pending, neither side submitted

        assertThrows(IllegalStateException.class, engine::advanceOneTick);
    }

    @Test
    void runningEngineTicksExactlyOncePerExternalCallWithNoDoubleTicking() {
        Engine engine = readyToRunEngine(standardSetup(arena01()), 42L);

        for (int expected = 1; expected <= 10; expected++) {
            engine.advanceOneTick();
            assertEquals(expected, engine.state().tickIndex());
        }
    }

    @Test
    void engineDrivesTheRoundToCompletionAndBecomesFinished() {
        Engine engine = readyToRunEngine(standardSetup(arena01()), 42L);

        int ticks = 0;
        while (!engine.isFinished()) {
            engine.advanceOneTick();
            ticks++;
            assertTrue(ticks < 2000, "round did not finish in a reasonable number of ticks");
        }

        assertTrue(engine.round().isOver());
        assertFalse(engine.state().eventStream().events().isEmpty());
    }

    @Test
    void liveRunAndJournalReplayProduceTheSameEventHash() {
        RoundSetup setup = standardSetup(arena01());
        long seed = 44L;

        Engine live = readyToRunEngine(setup, seed);
        while (!live.isFinished()) {
            live.advanceOneTick();
        }
        String liveHash = live.state().eventStream().contentHash();
        List<AcceptedInput> journal = live.journal();

        Engine replay = new Engine(setup, seed);
        replay.submit(new DummyController().decide(replay.advanceToNextDecisionPoint()));
        replay.advanceToNextDecisionPoint();
        for (AcceptedInput input : journal) {
            replay.submit(input.side(), input.decision());
        }
        while (!replay.isFinished()) {
            replay.advanceOneTick();
        }

        assertEquals(liveHash, replay.state().eventStream().contentHash());
    }

    @Test
    void advanceOneTickIsANoOpOnceAnAlreadyFinishedRoundAwareEngine() {
        Engine engine = readyToRunEngine(standardSetup(arena01()), 42L);
        while (!engine.isFinished()) {
            engine.advanceOneTick();
        }
        int tickIndexAtFinish = engine.state().tickIndex();

        engine.advanceOneTick();
        engine.advanceOneTick();

        assertTrue(engine.isFinished());
        assertEquals(tickIndexAtFinish, engine.state().tickIndex());
    }

    @Test
    void driverFactoryReceivesTheAssemblyAndEngineBeforeTheRoundStarts() {
        RoundSetup setup = standardSetup(arena01());
        var seenTactical = new Object() { io.github.unofficialret3.cssim.engine.ai.TacticalAi value; };
        Engine engine = new Engine(setup, 42L, (assembly, e) -> {
            seenTactical.value = assembly.tactical();
            return assembly.look();
        });
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new Acknowledge());
        engine.submit(Side.CT, new Acknowledge());

        assertNotNull(seenTactical.value);
        assertNotNull(engine.driver());
        assertNotNull(engine.simulator());
        assertEquals(10, engine.round().players().size());
    }
}
