package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * One slot's requested utility throw priority (roadmap I, §4.4): a kind and a zone to
 * favor, never an authored landing cell — {@code engine.ai.UtilityPlanner} keeps owning
 * exact target selection and opportunity evaluation; this only names a preference.
 *
 * @param kind the requested utility kind
 * @param zone the zone to favor a throw toward
 */
public record UtilityObjective(UtilityKind kind, ZoneId zone) {

    /**
     * Validates a utility objective.
     *
     * @throws NullPointerException if either argument is null
     */
    public UtilityObjective {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(zone, "zone");
    }
}
