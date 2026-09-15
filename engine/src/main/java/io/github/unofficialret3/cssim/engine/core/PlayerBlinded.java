package io.github.unofficialret3.cssim.engine.core;

/**
 * A flashbang exposure actually blinded a player (roadmap H2) — only emitted when
 * {@code fullBlindTicks > 0 || fadeTicks > 0}; a victim at or past the flash's
 * effective range gets neither this event nor any state change.
 *
 * @param tickIndex      the tick this happened on
 * @param thrower        the player who threw the flash
 * @param victim         the player blinded
 * @param fullBlindTicks how many ticks of full blindness this exposure caused
 * @param fadeTicks      how many ticks of fading reaction penalty follow
 */
public record PlayerBlinded(int tickIndex, PlayerId thrower, PlayerId victim, int fullBlindTicks, int fadeTicks)
        implements Event {
}
