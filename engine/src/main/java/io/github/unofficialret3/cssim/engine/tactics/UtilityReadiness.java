package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;

import java.util.Objects;

/**
 * One designated thrower's timestamped readiness stage (roadmap I, P6/§7.4) —
 * "issuing a call alone cannot release the group."
 *
 * @param thrower the player this readiness is tracked for
 * @param stage   their current stage
 * @param tick    the tick this stage was reached
 */
public record UtilityReadiness(PlayerId thrower, ReadinessStage stage, int tick) {

    /**
     * Validates a readiness record.
     *
     * @throws NullPointerException     if {@code thrower} or {@code stage} is null
     * @throws IllegalArgumentException if {@code tick} is negative
     */
    public UtilityReadiness {
        Objects.requireNonNull(thrower, "thrower");
        Objects.requireNonNull(stage, "stage");
        if (tick < 0) throw new IllegalArgumentException("tick must be nonnegative, was " + tick);
    }
}
