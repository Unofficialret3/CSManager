package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;

import java.util.Objects;

/**
 * True when the designated IGL's freshest, decayed confidence of enemy presence in
 * {@code zone} is at least {@code threshold} (roadmap I, P6/§7.1's "fresh enemy
 * confidence in a zone") — never {@link TriState#FALSE}: "lack of a sighting is not
 * proof of emptiness," so anything short of {@code threshold} reads as {@link
 * TriState#UNKNOWN}, never a confident negative.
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
        double maxConfidence = maxDecayedConfidenceInZone(view, zone);
        return maxConfidence >= threshold ? TriState.TRUE : TriState.UNKNOWN;
    }

    /** Shared by {@link EstimatedResistanceAtMost} and, cross-package, by {@code
     *  engine.igl.MidRoundCaller} — the freshest decayed confidence of any tracked
     *  enemy belief in {@code zone}, {@code 0} if none exists. */
    public static double maxDecayedConfidenceInZone(RestrictedRoundView view, ZoneId zone) {
        double max = 0.0;
        for (EnemyBelief belief : view.enemyBeliefs()) {
            if (belief.lastKnownZone().equals(zone)) {
                double decayed = BeliefState.decayedConfidence(belief, view.globalTick(), view.observerGameSense());
                max = Math.max(max, decayed);
            }
        }
        return max;
    }
}
