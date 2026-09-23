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
    void timeCannotInventAThrowAndAirborneSmokeSurvivesThrowerDeath() {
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

        // Initial attachment registers the real plan request. Only simulator ticks
        // advance the physical lifecycle and the executor's shared clock.
        for (int tick = 0; tick < 5; tick++) {
            simulator.advanceOneTick();
        }
        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());

        for (int tick = 0; tick < 10; tick++) {
            simulator.advanceOneTick();
        }
        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage(), "time alone must never invent a throw");
        simulator.throwSmoke(new PlayerId(1), map.walkableCellsInZone(new ZoneId("MID")).getFirst());
        simulator.advanceOneTick();
        assertEquals(ReadinessStage.THROWN, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());
        round.applyDamage(new PlayerId(1), 1000); // already airborne smoke still blooms


        for (int tick = 0; tick < 80; tick++) {
            simulator.advanceOneTick();
        }
        assertEquals(ReadinessStage.BLOOMED_OR_DETONATED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());
        for(int tick=0;tick<io.github.unofficialret3.cssim.engine.utility.SmokeCloud.ACTIVE_TICKS+10;tick++) simulator.advanceOneTick();
        assertEquals(ReadinessStage.EXPIRED,executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage());
    }

    @Test
    void aPreviousThrowAtTheSameTickCannotSatisfyANewRequest() {
        var map=arena01();var players=tenPlayers(map);
        var tactical=new TacticalAi(map,players,new ZoneId("A_SITE"),new ZoneId("B_SITE"),weights(),new Rng(1L));
        var plan=RoundTactics.single(definitionWithUtility(map));
        var noOp=new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId player) { return 0; }
        };
        var ids=players.stream().filter(p -> p.side()==Side.T).map(Player::id).toList();
        var executor=new GameplanPhaseExecutor(noOp,tactical,Map.of(Side.T,plan),Map.of(Side.T,ids),
                Map.of(Side.T,ids.getFirst()),map,players);
        var simulator=newSimulator(freshRound(map,players),map,tactical,executor);
        simulator.throwSmoke(ids.getFirst(),map.walkableCellsInZone(new ZoneId("MID")).getFirst());
        executor.attachSimulator(simulator); // a later request, but still tick zero
        for(int tick=0;tick<80;tick++) simulator.advanceOneTick();
        assertTrue(simulator.friendlyUtility(Side.T).getFirst().effectTick()>=0);
        assertEquals(ReadinessStage.CALLED,executor.utilityReadinessForTesting(ids.getFirst()).orElseThrow().stage());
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


        round.applyDamage(new PlayerId(1), 1000);
        for (int tick = 0; tick < 40; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals(ReadinessStage.CALLED, executor.utilityReadinessForTesting(new PlayerId(1)).orElseThrow().stage(),
                "a dead thrower's readiness must freeze, never advancing past CALLED");
    }
}
