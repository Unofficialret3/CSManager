package io.github.unofficialret3.cssim.engine.core;

/**
 * Placeholder {@link Controller} that acknowledges every decision point without making
 * any real choice. Stands in until Block I's IGL-AI (instant-sim) or the viewer's human
 * input (live match) exist — both will implement {@link Controller} the same way this
 * does, just returning an actual decision instead of a no-op.
 */
public final class DummyController implements Controller {

    /**
     * Creates a dummy controller.
     */
    public DummyController() {
    }

    /**
     * Always acknowledges, regardless of the decision point.
     *
     * @param decisionPoint the point the engine is currently paused at (ignored)
     * @return a new {@link Acknowledge}
     */
    @Override
    public Decision decide(DecisionPoint decisionPoint) {
        return new Acknowledge();
    }
}
