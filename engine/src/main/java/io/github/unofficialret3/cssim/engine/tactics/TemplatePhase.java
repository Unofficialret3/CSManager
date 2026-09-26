package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * One phase of a {@link GameplanTemplate} (roadmap gate 2, §3.1) — the template
 * counterpart of {@link GameplanPhase}: slot groups summing to five players instead
 * of five literal {@link GameplanSlot}s, and {@link TemplateTransition}s instead of
 * {@link PhaseTransition}s.
 *
 * @param id          this phase's identifier, unique within its template
 * @param slotGroups  this phase's slot groups; sizes must sum to exactly five
 * @param transitions this phase's outgoing edges, in authored order
 */
public record TemplatePhase(String id, List<TemplateSlotGroup> slotGroups, List<TemplateTransition> transitions) {

    /**
     * Validates this phase.
     *
     * @throws NullPointerException     if any argument, or any list element, is null
     * @throws IllegalArgumentException if {@code id} is blank, or {@code
     *                                  slotGroups}' sizes don't sum to exactly five
     */
    public TemplatePhase {
        Objects.requireNonNull(id, "id");
        slotGroups = List.copyOf(Objects.requireNonNull(slotGroups, "slotGroups"));
        transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        int total = slotGroups.stream().mapToInt(TemplateSlotGroup::size).sum();
        if (total != 5) {
            throw new IllegalArgumentException("slotGroups must sum to exactly five slots, got " + total);
        }
    }
}
