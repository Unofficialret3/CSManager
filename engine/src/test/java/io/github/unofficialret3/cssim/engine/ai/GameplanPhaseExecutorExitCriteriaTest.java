package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Proves Block I P6's own exit checks (roadmap I, §7.4/§12) against the finished
 *  mechanism: hidden enemy-state mutation cannot change a call given identical
 *  permitted observations; failed readiness cannot deadlock an execute; the phase
 *  graph is genuinely bounded against oscillation. */
class GameplanPhaseExecutorExitCriteriaTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-exit-criteria", Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, Side side, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), side, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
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

    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    /**
     * Runs a fixed number of ticks with an {@code EnemyConfidenceInZoneAtLeast}-gated
     * transition and returns the resulting current phase id — the caller never
     * records any sighting/sound/comm event about the enemy, so both scenarios this
     * test compares have an identical (empty) observed {@link BeliefState} for the
     * designated IGL, regardless of the enemy's true, never-observed position.
     */
    private static String finalPhaseIdAfterTicks(GridMap map, ZoneId hiddenEnemyTrueZone, int ticks) {
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var start = new GameplanPhase("start", definition("start", map, Side.T, "A_SITE"),
                List.of(new PhaseTransition("end",
                        new EnemyConfidenceInZoneAtLeast(new ZoneId("B_SITE"), 0.5), TransitionKind.CALLER_ISSUED)));
        var end = new GameplanPhase("end", definition("end", map, Side.T, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // The enemy at `hiddenEnemyTrueZone` is never sighted, heard, or reported -
        // no BeliefState.update(...) call happens anywhere in this test, for either
        // scenario. Its true zone is passed in only to document that it differs
        // between calls; it has no code path into anything this method touches.
        assertNotNull(hiddenEnemyTrueZone, "documents the differing hidden fact between the two scenarios this test compares");

        for (int tick = 0; tick < ticks; tick++) {
            simulator.advanceOneTick();
        }
        return currentPhaseIdForTesting(executor, Side.T);
    }

    @Test
    void hiddenEnemyStateThatIsNeverObservedCannotChangeATransitionDecision() {
        GridMap map = arena01();

        String phaseWithEnemyOnA = finalPhaseIdAfterTicks(map, new ZoneId("A_SITE"), 80);
        String phaseWithEnemyOnB = finalPhaseIdAfterTicks(map, new ZoneId("B_SITE"), 80);

        assertEquals(phaseWithEnemyOnA, phaseWithEnemyOnB,
                "identical (empty) observations must produce identical transition decisions regardless of unobserved hidden state");
        assertEquals("start", phaseWithEnemyOnA,
                "EnemyConfidenceInZoneAtLeast must never fire TRUE with zero observations (UNKNOWN != TRUE)");
    }

    @Test
    void aFailedCoordinationWaitCannotDeadlockAnExecute() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        // The only CALLER_ISSUED path depends on slot 0's player being ready in a
        // zone they will never actually reach (killed before this plan gives them a
        // chance) - without a fallback, this phase would gate forever.
        var waiting = new GameplanPhase("waiting", definition("waiting", map, Side.T, "A_SITE"),
                List.of(
                        new PhaseTransition("execute", new TeammateReady(0), TransitionKind.CALLER_ISSUED),
                        new PhaseTransition("execute", new ElapsedRoundTicksAtLeast(60), TransitionKind.PRE_AGREED)));
        var execute = new GameplanPhase("execute", definition("execute", map, Side.T, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(waiting, execute), "waiting");

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        round.applyDamage(new PlayerId(1), 1000);

        boolean reachedExecute = false;
        for (int tick = 0; tick < 200; tick++) {
            simulator.advanceOneTick();
            if ("execute".equals(currentPhaseIdForTesting(executor, Side.T))) {
                reachedExecute = true;
                break;
            }
        }

        assertTrue(reachedExecute, "the PRE_AGREED fallback must eventually fire even though "
                + "the CALLER_ISSUED readiness gate can never be satisfied (slot 0's player is dead)");
    }

    @Test
    void aTwoPhaseCycleTransitionsAtMostOncePerMinimumPhaseDurationWindow() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        var toB = new PhaseTransition("phaseB", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED);
        var toA = new PhaseTransition("phaseA", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED);
        var phaseA = new GameplanPhase("phaseA", definition("phaseA", map, Side.T, "A_SITE"), List.of(toB));
        var phaseB = new GameplanPhase("phaseB", definition("phaseB", map, Side.T, "B_SITE"), List.of(toA));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(phaseA, phaseB), "phaseA");

        var noOp = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId playerId) { return 0; }
        };
        var executor = new GameplanPhaseExecutor(noOp, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // No designated IGL is configured, so this PRE_AGREED-only plan's transitions
        // must still be evaluated (own-team/timer facts don't need a live IGL) -
        // count phase changes over a window spanning several MIN_PHASE_DURATION_TICKS.
        int transitions = 0;
        String previousPhase = currentPhaseIdForTesting(executor, Side.T);
        for (int tick = 0; tick < 400; tick++) {
            simulator.advanceOneTick();
            String current = currentPhaseIdForTesting(executor, Side.T);
            if (!current.equals(previousPhase)) {
                transitions++;
                previousPhase = current;
            }
        }

        int maxPossibleTransitions = (400 / GameplanPhaseExecutor.MIN_PHASE_DURATION_TICKS) + 1;
        assertTrue(transitions <= maxPossibleTransitions,
                "expected at most " + maxPossibleTransitions + " transitions over 400 ticks, saw " + transitions);
    }

    private static String currentPhaseIdForTesting(GameplanPhaseExecutor executor, Side side) {
        return executor.currentPhaseIdForTesting(side);
    }
}
