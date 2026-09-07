package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Controller;
import io.github.unofficialret3.cssim.engine.core.Decision;
import io.github.unofficialret3.cssim.engine.core.DecisionPoint;
import io.github.unofficialret3.cssim.engine.core.DummyController;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.MatchSetup;
import io.github.unofficialret3.cssim.engine.map.MapId;

/**
 * Smoke-test entry point for Block A: runs a fixed number of empty ticks and prints the
 * resulting round-log. Not the real batch CLI — {@code --a/--b/--map/--n/--seed/--out}
 * argument parsing is Block D's D1, once there's a roster/economy/map worth pointing at.
 */
public final class Main {

    private static final int TICK_COUNT = 100;
    private static final long SEED = 42L;

    private Main() {
    }

    /**
     * Runs the smoke test and prints the round-log to standard out.
     *
     * @param args unused for now
     */
    public static void main(String[] args) {
        MatchSetup setup = new MatchSetup(new MapId("arena_01"));
        Engine engine = new Engine(setup, SEED);
        Controller controller = new DummyController();

        // Roadmap 1.9's loop, verbatim in shape - today this handles exactly one
        // decision point (MatchStart) before isFinished() is already true.
        while (!engine.isFinished()) {
            DecisionPoint decisionPoint = engine.advanceToNextDecisionPoint();
            Decision decision = controller.decide(decisionPoint);
            engine.submit(decision);
        }

        for (int i = 0; i < TICK_COUNT; i++) {
            engine.advanceOneTick();
        }

        RoundLogFormatter formatter = new RoundLogFormatter();
        for (var event : engine.state().eventStream().events()) {
            System.out.println(formatter.format(event));
        }
    }
}
