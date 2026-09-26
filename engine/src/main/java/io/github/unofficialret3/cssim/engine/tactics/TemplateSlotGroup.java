package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;
import java.util.Optional;

/**
 * One group of players within a {@link TemplatePhase}, all moving to the same
 * target (roadmap gate 2, §3.1) — expands into that many {@link GameplanSlot}s at
 * instantiation time.
 *
 * @param size     how many of the five slots this group covers
 * @param target   where this group goes
 * @param utility  this group's requested utility, if any — applied to every slot
 *                 in the group identically (a group never splits its utility
 *                 request across its own members)
 */
public record TemplateSlotGroup(int size, TemplateZoneRef target, Optional<TemplateUtility> utility) {

    /**
     * Validates this group.
     *
     * @throws NullPointerException     if {@code target} or {@code utility} is null
     * @throws IllegalArgumentException if {@code size} is not in {@code [1, 5]}
     */
    public TemplateSlotGroup {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(utility, "utility");
        if (size < 1 || size > 5) {
            throw new IllegalArgumentException("size must be in [1, 5], was " + size);
        }
    }
}
