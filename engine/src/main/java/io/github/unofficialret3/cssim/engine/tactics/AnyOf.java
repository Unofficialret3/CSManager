package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * True if at least one child predicate is true (roadmap I, P6/§7.1's "small bounded
 * ...any composition"). Stub — full implementation lands in this plan's own Task 5.
 *
 * @param predicates the children, 2-4 of them
 */
public record AnyOf(List<CallPredicate> predicates) implements CallPredicate {

    /**
     * Validates the child count.
     *
     * @throws NullPointerException     if {@code predicates}, or any element, is null
     * @throws IllegalArgumentException if {@code predicates} does not contain 2-4 entries
     */
    public AnyOf {
        predicates = List.copyOf(Objects.requireNonNull(predicates, "predicates"));
        if (predicates.size() < 2 || predicates.size() > 4) {
            throw new IllegalArgumentException("AnyOf needs 2-4 predicates, got " + predicates.size());
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        return TriState.UNKNOWN;
    }
}
