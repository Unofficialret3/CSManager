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

    /**
     * Decides how to respond to a decision point, given the restricted information
     * permitted at that point (roadmap I, P2/P5). Defaults to the content-free
     * {@link #decide(DecisionPoint)} for every controller before Block I's P5 has real
     * per-team knowledge to consult.
     *
     * @param decisionPoint the point the engine is currently paused at
     * @param view          the restricted information permitted at this decision point
     * @return the decision to pass to {@link Engine#submit(Side, Decision)}
     */
    default Decision decide(DecisionPoint decisionPoint, RoundDecisionView view) {
        return decide(decisionPoint);
    }
}
