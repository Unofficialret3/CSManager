package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * True only if every child predicate is true (roadmap I, P6/§7.1's "small bounded
 * all... composition"). Three-valued via {@link TriState#and}, folded left-to-right. Bounded to 2-4 children, so any single composition stays small and inspectable.
 *
 * @param predicates the children, 2-4 of them
 */
public record AllOf(List<CallPredicate> predicates) implements CallPredicate {

    /**
     * Validates the child count.
     *
     * @throws NullPointerException     if {@code predicates}, or any element, is null
     * @throws IllegalArgumentException if {@code predicates} does not contain 2-4 entries
     */
    public AllOf {
        predicates = List.copyOf(Objects.requireNonNull(predicates, "predicates"));
        if (predicates.size() < 2 || predicates.size() > 4) {
            throw new IllegalArgumentException("AllOf needs 2-4 predicates, got " + predicates.size());
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        TriState result = predicates.get(0).evaluate(view, activePhaseAssignment);
        for (int i = 1; i < predicates.size(); i++) {
            result = TriState.and(result, predicates.get(i).evaluate(view, activePhaseAssignment));
        }
        return result;
    }
}
