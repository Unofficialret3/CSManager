package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * One of a {@link GameplanDefinition}'s five player slots (roadmap I, §4.2): a role
 * reference, a required zone objective, and an optional utility priority.
 *
 * @param role             an {@code engine.ai.RoleCatalog} role name, or blank for no
 *                         role assignment
 * @param zoneObjective    the zone this slot is assigned to — every P3 slot has one;
 *                         this slice has no phase graph, so there is exactly one goal
 *                         per slot, not a sequence
 * @param utilityObjective this slot's requested utility priority, if any
 */
public record GameplanSlot(String role, ZoneId zoneObjective, Optional<UtilityObjective> utilityObjective) {

    /**
     * Validates a slot.
     *
     * @throws NullPointerException if any argument is null
     */
    public GameplanSlot {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(zoneObjective, "zoneObjective");
        Objects.requireNonNull(utilityObjective, "utilityObjective");
    }
}
