package io.github.unofficialret3.cssim.engine.core;

/**
 * Immutable combat debug snapshot; no mutable scheduler state escapes.
 * @param player actor
 * @param target current target, or null when idle/dead
 * @param phase current stage
 * @param remainingMs simulated milliseconds until the next phase boundary or fire
 */
public record CombatStatus(PlayerId player, PlayerId target, Phase phase, double remainingMs) {
    /** Stages of one player's shared combat timeline. */
    public enum Phase {
        /** No active target, including the interval after target death or round end. */
        IDLE,
        /** Processing newly acquired contact. */
        REACTING,
        /** Acquiring aim on the current target. */
        AIMING,
        /** Aim is ready; waiting on the shared weapon deadline, possibly before the first hit. */
        FIRING,
        /** Dead players have no pending attacks. */
        DEAD
    }
}
