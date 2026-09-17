package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControllerTest {

    /** A controller that only implements the single abstract method must still answer
     * the view-aware overload, by falling through to it (roadmap I, P2 §7). */
    @Test
    void viewAwareOverloadDefaultsToTheSingleArgumentMethod() {
        Controller controller = decisionPoint -> new Acknowledge();

        Decision decision = controller.decide(new RoundStart(0), new RoundDecisionView(Side.T, 0));

        assertEquals(new Acknowledge(), decision);
    }
}
