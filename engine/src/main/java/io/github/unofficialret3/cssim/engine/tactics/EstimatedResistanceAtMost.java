package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * True when {@code zone}'s estimated resistance is at most {@code level} (roadmap I,
 * P6/§7.1). Stub — full implementation lands in this plan's own Task 4.
 *
 * @param zone             the zone to estimate resistance for
 * @param alternativeZones the zones checked for competing evidence, non-empty
 * @param level            the resistance ceiling this predicate checks for
 */
public record EstimatedResistanceAtMost(ZoneId zone, List<ZoneId> alternativeZones, ResistanceLevel level)
        implements CallPredicate {

    /**
     * Validates this predicate's inputs.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  alternativeZones}, is null
     * @throws IllegalArgumentException if {@code alternativeZones} is empty
     */
    public EstimatedResistanceAtMost {
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(level, "level");
        alternativeZones = List.copyOf(Objects.requireNonNull(alternativeZones, "alternativeZones"));
        if (alternativeZones.isEmpty()) {
            throw new IllegalArgumentException("alternativeZones must not be empty");
        }
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return TriState.UNKNOWN;
    }
}
