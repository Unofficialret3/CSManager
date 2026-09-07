package io.github.unofficialret3.cssim.engine.core;

/**
 * The very first decision point of a match, before any tick has been advanced. Exists
 * today purely to prove the {@link Engine#advanceToNextDecisionPoint()}/
 * {@link Engine#submit(Decision)} mechanism end to end; later blocks may attach
 * starting-side or setup choices to it.
 */
public record MatchStart() implements DecisionPoint {
}
