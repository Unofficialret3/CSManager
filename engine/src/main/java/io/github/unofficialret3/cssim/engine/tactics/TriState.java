package io.github.unofficialret3.cssim.engine.tactics;

/**
 * A three-valued evaluation result for a {@link CallPredicate} (roadmap I, P6/§7.1):
 * {@code UNKNOWN} is a first-class outcome, not an error — "lack of a sighting is not
 * proof of emptiness," so a predicate that can't tell must say so rather than guessing
 * {@code FALSE}.
 */
public enum TriState {
    TRUE, FALSE, UNKNOWN;

    /**
     * Three-valued (Kleene) AND: {@code FALSE} if either operand is {@code FALSE},
     * else {@code UNKNOWN} if either is {@code UNKNOWN}, else {@code TRUE}.
     *
     * @param a one operand
     * @param b the other operand
     * @return the conjunction
     */
    public static TriState and(TriState a, TriState b) {
        if (a == FALSE || b == FALSE) return FALSE;
        if (a == UNKNOWN || b == UNKNOWN) return UNKNOWN;
        return TRUE;
    }

    /**
     * Three-valued (Kleene) OR: {@code TRUE} if either operand is {@code TRUE}, else
     * {@code UNKNOWN} if either is {@code UNKNOWN}, else {@code FALSE}.
     *
     * @param a one operand
     * @param b the other operand
     * @return the disjunction
     */
    public static TriState or(TriState a, TriState b) {
        if (a == TRUE || b == TRUE) return TRUE;
        if (a == UNKNOWN || b == UNKNOWN) return UNKNOWN;
        return FALSE;
    }
}
