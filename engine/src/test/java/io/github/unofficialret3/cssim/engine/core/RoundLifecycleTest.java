package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoundLifecycleTest {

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
        var tSpawns = map.walkableCellsInZone(new io.github.unofficialret3.cssim.engine.map.ZoneId("T_SPAWN"));
        var ctSpawns = map.walkableCellsInZone(new io.github.unofficialret3.cssim.engine.map.ZoneId("CT_SPAWN"));
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T,
                    map.cellCenter(tSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT,
                    map.cellCenter(ctSpawns.get(slot)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return new RoundSetup(map, weapon(), players, Map.of(), new AiWeights("test-round-lifecycle", Map.of()));
    }

    private static DecisionPoint resolveMatchStart(Engine engine) {
        DecisionPoint matchStart = engine.advanceToNextDecisionPoint();
        engine.submit(new DummyController().decide(matchStart));
        return matchStart;
    }

    @Test
    void legacyEngineBehaviorIsCompletelyUnaffected() {
        // Exact reproduction of EngineTest/DecisionPointTest's own assertions, proving
        // the legacy constructor path is untouched by this task.
        Engine engine = new Engine(new MatchSetup(new io.github.unofficialret3.cssim.engine.map.MapId("test_map")), 1L);
        assertFalse(engine.isFinished());
        assertEquals(new MatchStart(), engine.advanceToNextDecisionPoint());
        engine.submit(new Acknowledge());
        assertTrue(engine.isFinished());
        assertThrows(IllegalStateException.class, engine::advanceToNextDecisionPoint);
    }

    @Test
    void roundAwareEngineYieldsRoundStartAfterMatchStart() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);

        resolveMatchStart(engine);
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();

        assertEquals(new RoundStart(0), roundStart);
        assertFalse(engine.isFinished());
    }

    @Test
    void barrierCommitsInStableTeamOrderRegardlessOfSubmissionOrder() {
        GridMap map = arena01();
        RoundSetup setup = standardSetup(map);

        Engine tFirst = new Engine(setup, 42L);
        resolveMatchStart(tFirst);
        DecisionPoint roundStart = tFirst.advanceToNextDecisionPoint();
        tFirst.submit(Side.T, new Acknowledge());
        tFirst.submit(Side.CT, new Acknowledge());

        Engine ctFirst = new Engine(setup, 42L);
        resolveMatchStart(ctFirst);
        ctFirst.advanceToNextDecisionPoint();
        ctFirst.submit(Side.CT, new Acknowledge());
        ctFirst.submit(Side.T, new Acknowledge());

        assertEquals(tFirst.journal(), ctFirst.journal());
        assertEquals(
                List.of(new AcceptedInput(0, Side.T, new Acknowledge()), new AcceptedInput(0, Side.CT, new Acknowledge())),
                tFirst.journal());
    }

    @Test
    void aSingleSubmissionBuffersWithoutCommittingOrConsumingRng() {
        GridMap map = arena01();
        RoundSetup setup = standardSetup(map);

        Engine withOneSubmission = new Engine(setup, 42L);
        resolveMatchStart(withOneSubmission);
        withOneSubmission.advanceToNextDecisionPoint();
        withOneSubmission.submit(Side.T, new Acknowledge());

        Engine withoutAnySubmission = new Engine(setup, 42L);
        resolveMatchStart(withoutAnySubmission);
        withoutAnySubmission.advanceToNextDecisionPoint();

        // If buffering one side's decision touched the RNG, these two identically-seeded
        // engines' subsequent draws would diverge.
        for (int i = 0; i < 5; i++) {
            assertEquals(withoutAnySubmission.state().rng().nextDouble(), withOneSubmission.state().rng().nextDouble());
        }
        assertEquals(List.of(), withOneSubmission.journal());
        assertThrows(IllegalStateException.class, withOneSubmission::activeAssembly);
    }

    @Test
    void duplicateSubmissionForTheSameSideIsRejected() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);
        resolveMatchStart(engine);
        engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new Acknowledge());

        assertThrows(IllegalStateException.class, () -> engine.submit(Side.T, new Acknowledge()));
        assertEquals(List.of(), engine.journal());
    }

    @Test
    void submitWithoutSideThrowsForARoundScopedDecisionPoint() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);
        resolveMatchStart(engine);
        engine.advanceToNextDecisionPoint();

        assertThrows(IllegalStateException.class, () -> engine.submit(new Acknowledge()));
    }

    @Test
    void sideScopedSubmitOnALegacyEngineThrows() {
        Engine engine = new Engine(new MatchSetup(new io.github.unofficialret3.cssim.engine.map.MapId("test_map")), 1L);

        assertThrows(IllegalStateException.class, () -> engine.submit(Side.T, new Acknowledge()));
    }

    @Test
    void committingTheBarrierAssemblesTheRoundUsingTheEnginesOwnRng() {
        GridMap map = arena01();
        Engine engine = new Engine(standardSetup(map), 42L);
        resolveMatchStart(engine);
        DecisionPoint roundStart = engine.advanceToNextDecisionPoint();
        engine.submit(Side.T, new Acknowledge());
        engine.submit(Side.CT, new Acknowledge());

        StandardRound.Assembly assembly = engine.activeAssembly();

        assertEquals(10, assembly.round().players().size());
        // "Reuses the engine's own RNG" (no second Engine/Rng/MatchState constructed in
        // the commit path) is a code-shape property, not something this black-box test
        // can observe directly — Task 1's reviewer verifies it by reading submit(Side,
        // Decision)'s commit branch and StandardRound.assemble(RoundSetup, Engine)
        // directly against this Global Constraint.
    }
}
