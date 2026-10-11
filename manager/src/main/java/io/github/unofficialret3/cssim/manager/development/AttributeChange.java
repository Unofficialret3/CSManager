package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.manager.training.TrainingTarget.AttributeKey;
import java.util.Objects;

/** One immutable attribute's weekly development, retaining raw deltas before saturation.
 * @param attribute canonical match attribute
 * @param before finite value in [0,100] before development
 * @param training nonnegative raw targeted training gain
 * @param practice nonnegative raw official-series practice gain
 * @param decline nonnegative age-related loss, subtracted from the gains
 * @param after final value in [0,100], clamped after adding gains and subtracting decline
 */
public record AttributeChange(AttributeKey attribute, double before, double training,
                              double practice, double decline, double after) {
    /** Validates the identity, bounded values and finite nonnegative raw deltas.
     * @throws NullPointerException if attribute is null
     * @throws IllegalArgumentException if a value is non-finite, a delta is negative,
     *         or before/after is outside [0,100]
     */
    public AttributeChange {
        Objects.requireNonNull(attribute);
        if (!Double.isFinite(before) || before < 0 || before > 100
                || !Double.isFinite(after) || after < 0 || after > 100)
            throw new IllegalArgumentException("Attribute values must be finite and in [0,100]");
        for (double delta : new double[]{training, practice, decline}) {
            if (!Double.isFinite(delta) || delta < 0)
                throw new IllegalArgumentException("Development deltas must be finite and nonnegative");
        }
    }
}
