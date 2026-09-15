package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

/**
 * A grenade was thrown (roadmap Block H). Emitted immediately when thrown, not when it
 * lands or becomes active — {@link UtilityActive}/{@link PlayerBlinded} cover that.
 *
 * @param tickIndex the tick this happened on
 * @param thrower   the throwing player
 * @param kind      which grenade type
 * @param target    the cell it's thrown at
 */
public record UtilityThrown(int tickIndex, PlayerId thrower, UtilityKind kind, GridPosition target)
        implements Event {
}
