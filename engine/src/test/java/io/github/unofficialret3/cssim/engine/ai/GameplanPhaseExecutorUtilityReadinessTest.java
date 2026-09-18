package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPhaseExecutorUtilityReadinessTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-utility-readiness", Map.of());
    }

    private static List<Player> tenPlayers(GridMap map) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        return players;
    }

    private static RoundState freshRound(GridMap map, List<Player> players) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, new PlayerId(1));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), dummyWeapon(), driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    private static GameplanDefinition definitionWithUtility(GridMap map) {
        List<GameplanSlot> slots = new ArrayList<>();
        slots.add(new GameplanSlot("", new ZoneId("MID"), Optional.of(new UtilityObjective(UtilityKind.SMOKE, new ZoneId("MID")))));
        for (int i = 0; i < 4; i++) {
            slots.add(new GameplanSlot("", new ZoneId("MID"), Optional.empty()));
        }
        return new GameplanDefinition("start", "rev-1", map.mapId(), Side.T, "start", Set.of(TacticArchetype.DEFAULT), slots);
    }

    @Test
    void readinessAdvancesFromCalledToThrownToBloomedWhileAlive() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var start = new GameplanPhase("start", definitionWithUtility(map),
                List.of(new PhaseTransition("start", new ElapsedRoundTicksAtLeast(1_000_000), TransitionKind.PRE_AGREED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start), "start");
        List<PlayerId> ordered = List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, ordered), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // Force an immediate CALLED entry by issuing/delivering a call directly at
        // tick 0, bypassing the MIN_PHASE_DURATION_TICKS floor this test isn't
        // exercising - simplest way in is one real tick to prime everything, then
        // read back the readiness state as it advances over subsequent ticks.
        //
        // Drive through the simulator, not executor.advanceOneTick(round) directly -
        // only RoundSimulator.advanceOneTick() ever bumps the engine's tick clock
        // (via Engine#advanceInternalTick()), and GameplanPhaseExecutor reads that
        // same clock (simulator.currentTick()) for "now". Calling the driver's own
        // advanceOneTick in a bare loop would leave "now" frozen at 0 forever.
        for (int tick = 0; tick < 1; tick++) {
            simulator.advanceOneTick();
        }

        // Manually seed a CALLED entry the way a real delivered call would, since this
        // test's plan's own transition never fires (by design, to isolate readiness
        // progression from phase-transition timing).
        executor.seedUtilityReadinessForTesting(new PlayerId(1));

        for (int tick = 0; tick < 5; tick++) {
            simulator.advanceOneTick();
        }
        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());

        for (int tick = 0; tick < 10; tick++) {
            simulator.advanceOneTick();
        }
        assertEquals(ReadinessStage.THROWN, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());

        for (int tick = 0; tick < 20; tick++) {
            simulator.advanceOneTick();
        }
        assertEquals(ReadinessStage.BLOOMED_OR_DETONATED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());
    }

    @Test
    void readinessFreezesOnDeath() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var start = new GameplanPhase("start", definitionWithUtility(map),
                List.of(new PhaseTransition("start", new ElapsedRoundTicksAtLeast(1_000_000), TransitionKind.PRE_AGREED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start), "start");
        List<PlayerId> ordered = List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, ordered), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);
        // See the sibling test above for why this drives through the simulator rather
        // than calling executor.advanceOneTick(round) directly.
        simulator.advanceOneTick();
        executor.seedUtilityReadinessForTesting(new PlayerId(1));

        round.applyDamage(new PlayerId(1), 1000);
        for (int tick = 0; tick < 40; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage(),
                "a dead thrower's readiness must freeze, never advancing past CALLED");
    }
}
