package io.github.unofficialret3.cssim.engine.core;

/**
 * The bomb is held by a player.
 *
 * @param carrierId the carrying player
 */
public record Carried(PlayerId carrierId) implements BombState {
}
