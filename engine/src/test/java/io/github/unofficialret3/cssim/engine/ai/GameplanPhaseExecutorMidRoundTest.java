package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Covers Task 22's wiring of {@code MidRoundCaller} into {@link GameplanPhaseExecutor}.
 * Fixture construction mirrors {@link GameplanPhaseExecutorTest} exactly (same package,
 * same helpers, duplicated here since the originals are {@code private} to that class).
 */
class GameplanPhaseExecutorMidRoundTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-phase-executor-midround", Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), Side.T, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
    }

    /** Same as {@link #definition} but with caller-supplied tags, so a test can exercise
     *  {@code MidRoundCaller}'s tag-preference bonus. */
    private static GameplanDefinition definitionWithTags(String id, GridMap map, String zoneName, Set<TacticArchetype> tags) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), Side.T, id, tags, slotsAt(zoneName));
    }

    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    private static class NoOpDriver implements RoundDriver {
        int ticks = 0;
        @Override public void advanceOneTick(RoundState round) { ticks++; }
        @Override public double facingDegrees(PlayerId playerId) { return 0; }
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

    @Test
    void aDesignatedIglWithNoIglProfileSuppliedDefaultsToNeutralAndStillCompiles() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var start = new GameplanPhase("start", definition("start", map, "A_SITE"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED)));
        var end = new GameplanPhase("end", definition("end", map, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        // The pre-existing 7-arg constructor (no iglProfiles argument) must still
        // compile and behave exactly as before Task 22 - PRE_AGREED transitions never
        // consult iglProfiles/MidRoundCaller at all, so this is a pure compile/behavior
        // regression check for the delegating-constructor change in Step 4.
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        for (int tick = 0; tick < 80; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals("end", executor.currentPhaseIdForTesting(Side.T),
                "a PRE_AGREED transition must still fire unchanged when no iglProfiles map is supplied");
    }

    @Test
    void midRoundCallerIssuesACallWhenEvidenceStronglyFavorsOneOption() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        // Two CALLER_ISSUED options, both eligible immediately. "favored" implies
        // A_SITE and carries the IGL's top-preferred tag; "rival" implies B_SITE and
        // carries no matching tag. Strong sighting evidence on A_SITE removes
        // "favored"'s uncertainty penalty (MidRoundCaller never rewards raw enemy
        // presence - it only avoids penalizing a genuinely-observed site), and the
        // tag match adds a further, non-overlapping-with-noise bonus, so "favored"
        // always outscores "rival" regardless of the per-candidate noise draw.
        var favored = new GameplanPhase("favored", definitionWithTags("favored", map, "A_SITE", Set.of(TacticArchetype.RUSH)), List.of());
        var rival = new GameplanPhase("rival", definitionWithTags("rival", map, "B_SITE", Set.of(TacticArchetype.DEFAULT)), List.of());
        var start = new GameplanPhase("start", definition("start", map, "T_SPAWN"), List.of(
                new PhaseTransition("favored", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("rival", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, favored, rival), "start");

        // patience == 0.0 minimizes MidRoundCaller's forced-call ceiling (300 ticks,
        // igl-caller-weights.json's minForcedCallTicks) so this test only needs to
        // drive a few hundred ticks, not up to 900, to reach a deterministic outcome.
        var profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0, 0.0);
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players, Map.of(Side.T, profile));
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        simulator.beliefStateOf(new PlayerId(1)).update(
                new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 0, 0.95, InfoSource.SIGHT));

        // Past MIN_PHASE_DURATION_TICKS (50) so the phase graph is evaluated, and past
        // the reduced 300-tick forced-call ceiling plus call delivery delay, so the
        // decision is forced rather than left to margin timing precision.
        for (int tick = 0; tick < 320; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals("favored", executor.currentPhaseIdForTesting(Side.T),
                "MidRoundCaller must call the evidence-and-tag-favored option once forced");
    }

    @Test
    void aDeadIglStillIssuesACallFromTeammateReportsOnly() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var end = new GameplanPhase("end", definitionWithTags("end", map, "A_SITE", Set.of(TacticArchetype.RUSH)), List.of());
        var start = new GameplanPhase("start", definition("start", map, "T_SPAWN"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0, 0.0);
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players, Map.of(Side.T, profile));
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // Kill the designated IGL outright - buildView only checks igl != null, never
        // isAlive, so this is exactly the scenario the removed !iglAlive skip used to
        // block. This direct beliefStateOf(igl).update(...) injection stands in for a
        // living teammate's relayed report reaching the dead IGL's own belief state;
        // wiring the actual relay path is Task 24's job (per this task's brief).
        round.applyDamage(new PlayerId(1), 1000);
        simulator.beliefStateOf(new PlayerId(1)).update(
                new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 0, 0.95, InfoSource.SIGHT));

        for (int tick = 0; tick < 320; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals("end", executor.currentPhaseIdForTesting(Side.T),
                "a dead designated IGL must still be able to issue a CALLER_ISSUED call once scored evidence forces one");
    }
}
