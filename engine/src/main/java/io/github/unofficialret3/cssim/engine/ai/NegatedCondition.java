package io.github.unofficialret3.cssim.engine.ai;
import java.util.Objects;
/** Typed negation preserves condition content for deterministic replay identities.
 * @param condition condition whose result is inverted
 */
public record NegatedCondition(RoundCondition condition) implements RoundCondition {
    /** Validates the wrapped condition.
     * @throws NullPointerException for null condition
     */
    public NegatedCondition { Objects.requireNonNull(condition); }
    @Override public boolean holds(TacticalContext ctx,RoleAssignment assignment) { return !condition.holds(ctx,assignment); }
}
