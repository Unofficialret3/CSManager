package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A7: the {@link DecisionPoint}/{@link Controller} protocol from roadmap 1.9. Only one
 * decision point ({@link MatchStart}) exists at this stage — see {@link Engine}'s class
 * doc for what {@link Engine#isFinished()} means until Block C adds round-based ones.
 */
class DecisionPointTest {

    private static Engine engine() {
        return new Engine(new MatchSetup(new MapId("test_map")), 1L);
    }

    @Test
    void firstDecisionPointIsMatchStart() {
        Engine engine = engine();

        assertFalse(engine.isFinished());
        assertEquals(new MatchStart(), engine.advanceToNextDecisionPoint());
    }

    @Test
    void submittingMatchStartFinishesTheDecisionPointProtocol() {
        Engine engine = engine();

        engine.advanceToNextDecisionPoint();
        engine.submit(new Acknowledge());

        assertTrue(engine.isFinished());
    }

    @Test
    void advanceToNextDecisionPointAfterFinishedThrows() {
        Engine engine = engine();
        engine.advanceToNextDecisionPoint();
        engine.submit(new Acknowledge());

        assertThrows(IllegalStateException.class, engine::advanceToNextDecisionPoint);
    }

    @Test
    void submitWithoutPendingDecisionPointThrows() {
        Engine engine = engine();

        assertThrows(IllegalStateException.class, () -> engine.submit(new Acknowledge()));
    }

    @Test
    void dummyControllerDrivesTheFullRoadmapLoopToCompletion() {
        Engine engine = engine();
        Controller controller = new DummyController();

        while (!engine.isFinished()) {
            DecisionPoint decisionPoint = engine.advanceToNextDecisionPoint();
            Decision decision = controller.decide(decisionPoint);
            engine.submit(decision);
        }

        assertTrue(engine.isFinished());
    }
}
