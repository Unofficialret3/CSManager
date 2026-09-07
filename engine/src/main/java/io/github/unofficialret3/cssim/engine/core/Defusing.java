package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * The bomb is being defused. If the defuse would complete the same tick the fuse would
 * reach zero, the defuse wins — see {@link Bomb#advanceOneTick()}.
 *
 * @param defuserId            the defusing player
 * @param position             the planted cell
 * @param site                 the bomb site zone {@code position} belongs to
 * @param fuseTicksRemaining   ticks left until the bomb would explode
 * @param defuseTicksRemaining ticks left until defusing completes
 */
public record Defusing(
        PlayerId defuserId, GridPosition position, ZoneId site, int fuseTicksRemaining, int defuseTicksRemaining)
        implements BombState {
}
