package io.github.unofficialret3.cssim.engine.core;

/**
 * Decides how to respond to a {@link DecisionPoint}. Roadmap 1.9: in instant-sim this is
 * the IGL-AI, in a live match it's the player — both run through this exact same
 * interface and the exact same {@link Engine}, which is the whole point: the engine
 * never knows or cares which kind of controller it's talking to.
 */
@FunctionalInterface
public interface Controller {

    /**
     * Decides how to respond to a decision point.
     *
     * @param decisionPoint the point the engine is currently paused at
     * @return the decision to pass to {@link Engine#submit(Decision)}
     */
    Decision decide(DecisionPoint decisionPoint);
}
