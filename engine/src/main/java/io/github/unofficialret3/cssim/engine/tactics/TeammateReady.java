package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * True when the player currently bound to {@code slotIndex} in the active phase's
 * assignment is alive and standing in that slot's zone objective (roadmap I, P6/§7.1's
 * "observed teammate readiness") — authored by slot, since a plan is defined before
 * players are bound to it (roadmap I, P3). An own-team fact, never {@link
 * TriState#UNKNOWN}; dead counts as not ready.
 *
 * @param slotIndex the slot (0-4) this predicate reads readiness for
 */
public record TeammateReady(int slotIndex) implements CallPredicate {

    /**
     * Validates the slot index.
     *
     * @throws IllegalArgumentException if {@code slotIndex} is outside {@code [0, 4]}
     */
    public TeammateReady {
        if (slotIndex < 0 || slotIndex > 4) {
            throw new IllegalArgumentException("slotIndex must be in [0, 4], was " + slotIndex);
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(activePhaseAssignment, "activePhaseAssignment");
        PlayerId player = activePhaseAssignment.playerBySlot().get(slotIndex);
        ZoneId targetZone = activePhaseAssignment.plan().slots().get(slotIndex).zoneObjective();
        Optional<TeammateStatus> status = view.teammateStatuses().stream()
                .filter(candidate -> candidate.id().equals(player))
                .findFirst();
        boolean ready = status.isPresent() && status.get().alive() && status.get().zone().equals(Optional.of(targetZone));
        return ready ? TriState.TRUE : TriState.FALSE;
    }
}
