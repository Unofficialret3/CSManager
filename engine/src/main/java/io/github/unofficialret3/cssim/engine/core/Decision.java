package io.github.unofficialret3.cssim.engine.core;

/**
 * A {@link Controller}'s response to a {@link DecisionPoint} (roadmap 1.9). Sealed like
 * {@link DecisionPoint} and {@link Event}, for the same exhaustiveness reason.
 *
 * Only {@link Acknowledge} exists today — real decision content (e.g. selecting a
 * tactic) arrives once there's something to decide between (Block I).
 */
public sealed interface Decision permits Acknowledge {
}
