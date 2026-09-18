package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * True when {@code zone}'s estimated resistance is at most {@code level} (roadmap I,
 * P6/§7.1) — a processed judgment, not a raw confidence read, built only from
 * <em>positive</em> relative evidence: {@link ResistanceLevel#LOW} requires both weak
 * confidence in {@code zone} <em>and</em> strong confidence somewhere in {@code
 * alternativeZones} (the explicit "coverage assumption" this predicate's own data
 * makes visible) — never inferred from silence alone.
 *
 * @param zone             the zone to estimate resistance for
 * @param alternativeZones the zones checked for competing evidence, non-empty
 * @param level            the resistance ceiling this predicate checks for
 */
public record EstimatedResistanceAtMost(ZoneId zone, List<ZoneId> alternativeZones, ResistanceLevel level)
        implements CallPredicate {

    /** Decayed confidence at or above this counts as strong evidence. Unsourced
     *  placeholder, pending Block D6/G3 calibration. */
    static final double HIGH_THRESHOLD = 0.6;
    /** Decayed confidence below this counts as weak evidence. Unsourced placeholder. */
    static final double LOW_THRESHOLD = 0.3;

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
        double ownConfidence = EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone(view, zone);
        double bestAlternative = 0.0;
        for (ZoneId alternative : alternativeZones) {
            bestAlternative = Math.max(bestAlternative,
                    EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone(view, alternative));
        }
        ResistanceLevel estimate;
        if (ownConfidence >= HIGH_THRESHOLD) {
            estimate = ResistanceLevel.HIGH;
        } else if (ownConfidence < LOW_THRESHOLD && bestAlternative >= HIGH_THRESHOLD) {
            estimate = ResistanceLevel.LOW;
        } else {
            estimate = ResistanceLevel.MEDIUM;
        }
        return estimate.ordinal() <= level.ordinal() ? TriState.TRUE : TriState.FALSE;
    }
}
