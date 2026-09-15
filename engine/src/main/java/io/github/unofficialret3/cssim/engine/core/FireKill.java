package io.github.unofficialret3.cssim.engine.core;

/**
 * A player was killed by fire (roadmap H3) — structurally like {@link Kill}, but fire
 * isn't a firearm (no {@code WeaponDefinition}) and isn't tradeable (no shooter to
 * trade against), so this carries neither.
 *
 * @param tickIndex the tick this happened on
 * @param thrower   the player whose molotov/incendiary this is
 * @param victim    the player who died
 */
public record FireKill(int tickIndex, PlayerId thrower, PlayerId victim) implements Event {
}
