package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * One of a {@link TemplatePhase}'s outgoing edges (roadmap gate 2, §3.1/§4) — the
 * template counterpart of {@link PhaseTransition}, referencing a target phase by id
 * within the *instantiated* plan (for a {@code PRE_AGREED} transition, always a
 * phase of the same template; for a {@code CALLER_ISSUED} one on Default, one of
 * the other embedded tactics' first phase — see {@code TemplateInstantiator}).
 *
 * @param targetPhaseId the destination phase's id
 * @param kind          {@link TransitionKind#PRE_AGREED} or {@link TransitionKind#CALLER_ISSUED}
 * @param predicate     this transition's eligibility gate — a {@link
 *                      TemplatePredicate}, not a literal {@link CallPredicate}
 *                      directly: a predicate like "enemy confidence at the *other*
 *                      site" can't be a concrete {@code CallPredicate} until the
 *                      template is instantiated for a specific site
 */
public record TemplateTransition(String targetPhaseId, TransitionKind kind, TemplatePredicate predicate) {

    /**
     * Validates this transition.
     *
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code targetPhaseId} is blank
     */
    public TemplateTransition {
        Objects.requireNonNull(targetPhaseId, "targetPhaseId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(predicate, "predicate");
        if (targetPhaseId.isBlank()) {
            throw new IllegalArgumentException("targetPhaseId must not be blank");
        }
    }
}
