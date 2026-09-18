package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * One node of a {@link GameplanPlan}'s phase graph (roadmap I, P6): an unmodified P3
 * {@link GameplanDefinition} plus this phase's outgoing transitions.
 *
 * @param id          this phase's identifier, unique within its {@link GameplanPlan}
 * @param definition  this phase's slot assignments — exactly what a P3-P5
 *                    single-phase plan already was
 * @param transitions this phase's outgoing edges, evaluated in authored order — the
 *                    first whose predicate evaluates {@link TriState#TRUE} wins
 */
public record GameplanPhase(String id, GameplanDefinition definition, List<PhaseTransition> transitions) {

    /**
     * Validates and defensively copies a phase.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  transitions}, is null
     * @throws IllegalArgumentException if {@code id} is blank
     */
    public GameplanPhase {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(definition, "definition");
        transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
    }
}
