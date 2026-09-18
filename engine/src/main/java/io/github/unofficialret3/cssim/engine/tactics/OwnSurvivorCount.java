package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * True when own-team living-player count compares to {@code threshold} as specified
 * (roadmap I, P6/§7.1's "own survivor count") — an own-team fact, never {@link
 * TriState#UNKNOWN}.
 *
 * @param comparison which direction to compare
 * @param threshold  the survivor-count threshold
 */
public record OwnSurvivorCount(Comparison comparison, int threshold) implements CallPredicate {

    /** Which direction {@link OwnSurvivorCount} compares against its threshold. */
    public enum Comparison { AT_LEAST, AT_MOST }

    /**
     * Validates a threshold.
     *
     * @throws NullPointerException     if {@code comparison} is null
     * @throws IllegalArgumentException if {@code threshold} is negative
     */
    public OwnSurvivorCount {
        Objects.requireNonNull(comparison, "comparison");
        if (threshold < 0) {
            throw new IllegalArgumentException("threshold must be nonnegative, was " + threshold);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        long survivors = view.teammateStatuses().stream().filter(TeammateStatus::alive).count();
        boolean holds = comparison == Comparison.AT_LEAST ? survivors >= threshold : survivors <= threshold;
        return holds ? TriState.TRUE : TriState.FALSE;
    }
}
