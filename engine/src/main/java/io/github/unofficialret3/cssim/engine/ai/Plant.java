package io.github.unofficialret3.cssim.engine.ai;

/**
 * Carry the bomb to a site and plant it (roadmap F1). Wraps the existing
 * {@code RoundState#startPlant} mechanic — this action is only the decision to pursue
 * it, and to keep retrying it, until it succeeds or stops being eligible.
 */
public record Plant() implements TacticalAction {
}
