package io.github.unofficialret3.cssim.engine.ai;

/**
 * Go to the planted bomb and defuse it (roadmap F1). Wraps the existing
 * {@code RoundState#startDefuse} mechanic — this action is only the decision to pursue
 * it, and to keep retrying it, until it succeeds or stops being eligible.
 */
public record Defuse() implements TacticalAction {
}
