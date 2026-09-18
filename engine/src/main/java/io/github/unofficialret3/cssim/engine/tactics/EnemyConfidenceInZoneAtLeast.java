package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * True when the designated IGL's freshest, decayed confidence of enemy presence in
 * {@code zone} is at least {@code threshold} (roadmap I, P6/§7.1's "fresh enemy
 * confidence in a zone"). Stub — full implementation lands in this plan's own Task 4.
 *
 * @param zone      the zone to check confidence for
 * @param threshold the confidence threshold, in {@code [0, 1]}
 */
public record EnemyConfidenceInZoneAtLeast(ZoneId zone, double threshold) implements CallPredicate {

    /**
     * Validates the threshold.
     *
     * @throws NullPointerException     if {@code zone} is null
     * @throws IllegalArgumentException if {@code threshold} is non-finite or outside
     *                                  {@code [0, 1]}
     */
    public EnemyConfidenceInZoneAtLeast {
        Objects.requireNonNull(zone, "zone");
        if (!Double.isFinite(threshold) || threshold < 0 || threshold > 1) {
            throw new IllegalArgumentException("threshold must be in [0, 1], was " + threshold);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return TriState.UNKNOWN;
    }
}
