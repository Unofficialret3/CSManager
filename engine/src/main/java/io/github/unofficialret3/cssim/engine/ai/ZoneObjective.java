package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Marks the five {@link TacticalAction}s whose entire meaning is "go to this zone and
 * stay" — {@link Push}, {@link Hold}, {@link Rotate}, {@link Fallback}, {@link Trade} —
 * so {@code TacticalAi}'s shared executor and zone-based {@link Consideration}s (how
 * far is it, how many teammates are already there) can operate on them generically
 * instead of duplicating per-record-type logic five times over.
 */
public interface ZoneObjective {
    /**
     * Returns the zone this action is about.
     *
     * @return the target zone
     */
    ZoneId zone();
}
