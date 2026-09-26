package io.github.unofficialret3.cssim.engine.igl;

/**
 * {@link MidRoundCaller}'s scoring coefficients (roadmap gate 2, §4.8) — the
 * explicit, named knob set gate 4's tuning harness adjusts; every magnitude here
 * is an unsourced placeholder pending that calibration, matching this codebase's
 * existing convention for untuned constants throughout {@code ai}/{@code igl}.
 *
 * @param marginToCall            how much a candidate must beat "keep current" by
 *                                to actually be called
 * @param keepCurrentBaseMagnitude "keep current"'s score at the very start of a
 *                                 phase, before patience decay
 * @param minForcedCallTicks      the forced-call ceiling at {@code patience == 0}
 * @param maxForcedCallTicks      the forced-call ceiling at {@code patience == 1}
 * @param uncertaintyPenaltyMagnitude penalty for a candidate with literally zero
 *                                    evidence, scaled by {@code riskTolerance}
 * @param tagBonusMagnitude       bonus for a candidate whose target tags include
 *                                the IGL's top-ranked preferred tag
 * @param stickyBonusMagnitude    bonus for the previously-leading candidate,
 *                                scaled by {@code (1 - adaptability)}
 * @param noiseMagnitude          half-width of the per-candidate uniform noise term
 */
public record MidRoundWeights(double marginToCall, double keepCurrentBaseMagnitude, int minForcedCallTicks,
        int maxForcedCallTicks, double uncertaintyPenaltyMagnitude, double tagBonusMagnitude,
        double stickyBonusMagnitude, double noiseMagnitude) {

    /** Bundled defaults, loaded from {@code data/ai/igl-caller-weights.json} at
     *  class-init time via {@link MidRoundWeightsLoader}. */
    public static final MidRoundWeights DEFAULT = MidRoundWeightsLoader.loadBundled();

    /**
     * Validates this weight set.
     *
     * @throws IllegalArgumentException if any magnitude is negative, non-finite,
     *                                  or {@code minForcedCallTicks > maxForcedCallTicks}
     */
    public MidRoundWeights {
        requireNonNegative("marginToCall", marginToCall);
        requireNonNegative("keepCurrentBaseMagnitude", keepCurrentBaseMagnitude);
        if (minForcedCallTicks < 0 || maxForcedCallTicks < minForcedCallTicks) {
            throw new IllegalArgumentException("requires 0 <= minForcedCallTicks <= maxForcedCallTicks");
        }
        requireNonNegative("uncertaintyPenaltyMagnitude", uncertaintyPenaltyMagnitude);
        requireNonNegative("tagBonusMagnitude", tagBonusMagnitude);
        requireNonNegative("stickyBonusMagnitude", stickyBonusMagnitude);
        requireNonNegative("noiseMagnitude", noiseMagnitude);
    }

    private static void requireNonNegative(String name, double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and nonnegative, was " + value);
        }
    }
}
