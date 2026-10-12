package io.github.unofficialret3.cssim.engine.ai;

/** Internal approximation belongs only to information urgency, never shared contact beliefs. */
final class MapKnowledgeInference {
    /** Internal utility class is not instantiated by AI consumers. */
    private MapKnowledgeInference() { }

    /** Applies the approved bounded reliance on existing elimination evidence.
     * @param legacyUnaccounted legacy expected count in [0, aliveCount]
     * @param aliveCount positive living enemy count
     * @param knowledge finite frozen map knowledge in [0, 100]
     * @return bounded expected unaccounted count; exact legacy bits at neutral 50
     * @throws IllegalArgumentException if a value is nonfinite, out of bounds or count is not positive
     */
    static double unaccounted(double legacyUnaccounted, int aliveCount, double knowledge) {
        if (aliveCount <= 0 || !Double.isFinite(legacyUnaccounted)
                || legacyUnaccounted < 0 || legacyUnaccounted > aliveCount
                || !Double.isFinite(knowledge) || knowledge < 0 || knowledge > 100) {
            throw new IllegalArgumentException("Invalid inference count or map knowledge");
        }
        if (knowledge == 50) return legacyUnaccounted;
        double accounted = aliveCount - legacyUnaccounted;
        double factor = 0.8 + 0.004 * knowledge;
        return Math.max(0, Math.min(aliveCount, aliveCount - accounted * factor));
    }
}
