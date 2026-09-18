package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * One outgoing edge of a {@link GameplanPhase} (roadmap I, P6): fires when {@code
 * predicate} evaluates {@link TriState#TRUE}, moving the team to {@code
 * targetPhaseId}.
 *
 * @param targetPhaseId the {@link GameplanPhase#id()} this transition moves to
 * @param predicate     the condition gating this transition
 * @param kind          whether this transition keeps firing after the designated
 *                      IGL dies
 */
public record PhaseTransition(String targetPhaseId, CallPredicate predicate, TransitionKind kind) {

    /**
     * Validates a transition.
     *
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code targetPhaseId} is blank
     */
    public PhaseTransition {
        Objects.requireNonNull(targetPhaseId, "targetPhaseId");
        Objects.requireNonNull(predicate, "predicate");
        Objects.requireNonNull(kind, "kind");
        if (targetPhaseId.isBlank()) {
            throw new IllegalArgumentException("targetPhaseId must not be blank");
        }
    }
}
