package io.github.unofficialret3.cssim.engine.perception;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import java.util.Objects;
/** Directly observed enemy spending; reports the visible thrower's zone, never a hidden landing target.
 * @param observationId round-local identity used to deduplicate an observation
 * @param kind visibly thrown utility
 * @param zone observed thrower's zone
 * @param tick observation tick
 * @param source observation source (currently direct sight only)
 */
public record EnemyUtilityBelief(int observationId, UtilityKind kind, ZoneId zone, int tick, String source) {
    /** Validates an observation.
     * @throws NullPointerException for null content
     * @throws IllegalArgumentException for negative identity/time or unsupported source
     */
    public EnemyUtilityBelief {
        Objects.requireNonNull(kind);Objects.requireNonNull(zone);Objects.requireNonNull(source);
        if(observationId<0 || tick<0 || !source.equals("SIGHT")) throw new IllegalArgumentException("Invalid utility observation");
    }
}
