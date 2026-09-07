package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * The bomb is planted and ticking down to detonation.
 *
 * @param position           the planted cell
 * @param site               the bomb site zone {@code position} belongs to
 * @param fuseTicksRemaining ticks left until the bomb explodes
 */
public record Planted(GridPosition position, ZoneId site, int fuseTicksRemaining) implements BombState {
}
