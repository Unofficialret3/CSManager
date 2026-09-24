package io.github.unofficialret3.cssim.engine.core;

/**
 * Accepts the engine's cached buy-planner recommendation for this team at the current
 * {@link BuyStart} barrier, exactly as computed — resolved to its concrete purchase
 * list before commit, so replay never depends on re-deriving it from a later planner
 * implementation (see {@link Engine#submitBuyDecisions}).
 */
public record AcceptBuyRecommendation() implements BuyDecision {
}
