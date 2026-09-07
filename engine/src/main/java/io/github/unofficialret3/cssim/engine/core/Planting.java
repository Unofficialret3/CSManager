package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * The bomb is being planted.
 *
 * @param planterId      the planting player
 * @param position       the cell being planted on
 * @param site           the bomb site zone {@code position} belongs to
 * @param ticksRemaining ticks left until planting completes
 */
public record Planting(PlayerId planterId, GridPosition position, ZoneId site, int ticksRemaining)
        implements BombState {
}
