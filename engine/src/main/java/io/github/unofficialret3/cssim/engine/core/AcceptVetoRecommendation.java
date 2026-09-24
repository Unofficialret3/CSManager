package io.github.unofficialret3.cssim.engine.core;

/** Accepts the engine's cached {@link VetoPlanner} recommendation for this step exactly
 * as computed — resolved to a concrete map before commit, so replay never depends on
 * re-deriving it from a later planner implementation.
 */
public record AcceptVetoRecommendation() implements VetoDecision {
}
