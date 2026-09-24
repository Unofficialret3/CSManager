package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/** Pre-tactic purchase barrier; the engine awaits one atomic two-team batch.
 * @param context exact round context required when submitting purchases
 */
public record BuyStart(RoundContext context) implements DecisionPoint {
    /** Validates context.
     * @throws NullPointerException if context is null
     */
    public BuyStart { Objects.requireNonNull(context); }
}
