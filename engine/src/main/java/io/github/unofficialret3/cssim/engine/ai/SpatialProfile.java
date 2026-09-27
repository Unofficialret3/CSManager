package io.github.unofficialret3.cssim.engine.ai;

/**
 * The destination-scoring profile a {@link SpatialEvaluator} applies when realizing an
 * already-chosen {@link TacticalAction} (roadmap §2.1-C): one shared scoring contract,
 * eight normalized terms, with only the relative term weights and the objective term's
 * definition varying by profile. A profile never adds an action candidate, never draws
 * randomness and never changes which action the Gaussian action selector chose — it only
 * decides <em>where</em> an action is realized.
 *
 * <p>Weights are unsourced placeholders (the same status as every other {@code
 * TacticalAi} constant, pending gate-4 calibration). Every term is in {@code [0, 1]} and
 * the total is the weighted mean, so every profile's total score lies in the declared
 * normalized span {@code [0, 1]} used for shortlist-regret acceptance.
 *
 * <p>Package-private: only {@link TacticalAi} and {@link SpatialEvaluator} select
 * profiles; external callers observe the results through {@code SpatialSnapshot}.
 */
enum SpatialProfile {
    /** CT (or any) zone hold before a plant: watch the threat approach from cover. */
    HOLD(2.0, 2.0, 2.0, 1.0, 1.0, 1.0, 1.0, 2.0),
    /** T zone push/take before a plant: covered, supported positions, moderate travel. */
    PUSH(2.0, 2.0, 1.5, 1.5, 0.5, 1.0, 1.5, 2.0),
    /** Trade toward a teammate's believed killer: arrive quickly with the angle. */
    TRADE(2.0, 1.0, 2.0, 1.0, 0.5, 0.5, 2.5, 1.0),
    /** Retreat one zone: a near, covered cell with an escape line, never "farthest". */
    FALLBACK(1.0, 3.0, 0.5, 1.5, 2.0, 0.0, 3.0, 1.0),
    /** A short peek into a neighboring zone: nearest useful angle. */
    PEEK(1.0, 0.5, 3.0, 0.0, 1.0, 0.0, 3.0, 0.5),
    /** Carrier staging inside a received non-site goal zone while awaiting release. */
    STAGING(1.0, 2.0, 0.5, 1.0, 1.0, 0.0, 2.0, 1.0),
    /** CT post-plant at the bomb site: guard the planted cell or stage at a CT entry. */
    RETAKE(3.0, 2.0, 1.0, 1.5, 0.5, 0.5, 2.0, 2.0),
    /** T post-plant at the bomb site: sight of the planted cell from a useful range. */
    BOMB_DEFENSE(3.0, 2.0, 1.5, 1.0, 1.0, 0.5, 1.0, 2.0);

    /** Stable diagnostic labels for the eight terms, in {@link #weights()} order. */
    static final String[] TERM_LABELS = {"objective", "cover", "angles", "support", "escape", "role", "travel", "spacing"};

    private final double[] weights;

    SpatialProfile(double objective, double cover, double angles, double support, double escape, double role,
            double travel, double spacing) {
        this.weights = new double[]{objective, cover, angles, support, escape, role, travel, spacing};
    }

    /** Returns this profile's eight term weights, in {@link #TERM_LABELS} order — a
     *  fresh copy, so no caller can mutate the shared enum constant. */
    double[] weights() {
        return weights.clone();
    }

    /** Returns one term weight without copying the whole array.
     * @param term index into {@link #TERM_LABELS} */
    double weight(int term) {
        return weights[term];
    }

    /** Returns the sum of this profile's weights, the normalizer that maps a weighted
     *  term sum into {@code [0, 1]}. */
    double weightSum() {
        double sum = 0;
        for (double w : weights) {
            sum += w;
        }
        return sum;
    }
}
