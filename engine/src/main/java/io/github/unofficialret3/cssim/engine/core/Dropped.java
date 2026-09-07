package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.Position;

/**
 * The bomb is on the ground, unclaimed — typically because its carrier died.
 *
 * @param position where the bomb was dropped
 */
public record Dropped(Position position) implements BombState {
}
