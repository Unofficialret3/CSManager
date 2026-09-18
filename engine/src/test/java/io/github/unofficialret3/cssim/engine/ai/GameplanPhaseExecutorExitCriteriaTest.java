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
     * Builds the same ten players {@link #tenPlayers} does, except the five CT
     * players spawn inside {@code ctZone} instead of always at {@code CT_SPAWN} — used
     * to give the two scenarios in {@link
     * #hiddenEnemyStateThatIsNeverObservedCannotChangeATransitionDecision} a genuinely
     * different real enemy position. Cells are taken from the end of {@code
     * walkableCellsInZone}'s row-major-scan list (deliberately the far side of the
     * zone from where T spawns, which {@link #tenPlayers} always takes from the start
     * of its own list) rather than the zone's first cells, specifically to keep this
     * placement out of {@code arena_01}'s one open, wall-free top corridor connecting
     * {@code T_SPAWN} directly to {@code A_SITE} — a real, unobstructed sightline would
     * let the engine's own automatic perception (not this test) hand the IGL a real
     * observation, defeating the "hidden state that is never observed" premise this
     * test exists to check.
     */
    private static List<Player> tenPlayersWithCtAt(GridMap map, ZoneId ctZone) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctCells = map.walkableCellsInZone(ctZone);
        for (int i = 0; i < 5; i++) {
            var cell = ctCells.get(ctCells.size() - 1 - (i % ctCells.size()));
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(cell), 200), Attributes.AVERAGE));
        }
        return players;
    }

    /**
     * Runs a fixed number of ticks with an {@code EnemyConfidenceInZoneAtLeast}-gated
     * transition and returns the resulting current phase id. The CT team's real
     * position genuinely differs between the two scenarios this test compares (see
     * {@link #tenPlayersWithCtAt}), but no code path here ever calls {@code
     * BeliefState.update(...)} (or anything that feeds one) for the T-side designated
     * IGL — its own *observed* belief about the enemy stays empty in both runs
     * regardless of where the enemy truly, physically is.
     */
    private static String finalPhaseIdAfterTicks(GridMap map, ZoneId hiddenEnemyTrueZone, int ticks) {
        List<Player> players = tenPlayersWithCtAt(map, hiddenEnemyTrueZone);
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

        // Exact expected count, hand-traced against the live tick-ordering contract:
        // RoundSimulator.advanceOneTick() calls the driver (this executor, via `ai`)
        // BEFORE bumping the engine clock, so the k-th call to simulator.advanceOneTick()
        // (k = 1..400) sees now = simulator.currentTick() = k-1 - i.e. "now" takes every
        // value 0..399 in order, once each, over this loop. enteredPhaseTick starts at 0;
        // both toB/toA use ElapsedRoundTicksAtLeast(0), always TRUE once evaluated, and
        // are PRE_AGREED so they still fire with no designated IGL. A transition is only
        // considered once now - enteredPhaseTick >= MIN_PHASE_DURATION_TICKS (50), and
        // re-arms enteredPhaseTick to the firing tick - so firings land at exactly
        // now = 50, 100, 150, 200, 250, 300, 350 (the next threshold, 400, is never
        // reached since now maxes out at 399): 7 transitions total, no more, no fewer.
        int maxPossibleTransitions = (400 / GameplanPhaseExecutor.MIN_PHASE_DURATION_TICKS) + 1;
        assertTrue(transitions <= maxPossibleTransitions,
                "expected at most " + maxPossibleTransitions + " transitions over 400 ticks, saw " + transitions);
        assertEquals(7, transitions,
                "expected exactly 7 transitions (firing at ticks 50/100/.../350) over 400 ticks, saw " + transitions
                        + " - a lower bound is required so this test can actually fail against the old no-designated-IGL "
                        + "bug (zero transitions ever evaluated), which an upper-bound-only assertion cannot catch");
    }

    private static String currentPhaseIdForTesting(GameplanPhaseExecutor executor, Side side) {
        return executor.currentPhaseIdForTesting(side);
    }
}
