package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * True once at least {@code ticks} round-relative ticks have elapsed (roadmap I,
 * P6/§7.1's "elapsed round/phase time") — an own-team timing fact, never {@link
 * TriState#UNKNOWN}.
 *
 * @param ticks the threshold, in round-relative ticks
 */
public record ElapsedRoundTicksAtLeast(int ticks) implements CallPredicate {

    /**
     * Validates the threshold.
     *
     * @throws IllegalArgumentException if {@code ticks} is negative
     */
    public ElapsedRoundTicksAtLeast {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be nonnegative, was " + ticks);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return view.roundTick() >= ticks ? TriState.TRUE : TriState.FALSE;
    }
}
