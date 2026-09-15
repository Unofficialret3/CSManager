package io.github.unofficialret3.cssim.engine.core;

/**
 * Applied fire damage (roadmap H3) — structurally like {@link Damage}, but fire isn't
 * a firearm, so this carries no {@code WeaponDefinition}. Capped at the victim's
 * health before the hit, same as {@link Damage}; no overkill.
 *
 * @param tickIndex simulation tick
 * @param thrower   the player whose molotov/incendiary this is
 * @param victim    the player taking damage
 * @param amount    actual health removed, including lethal damage
 */
public record FireDamage(int tickIndex, PlayerId thrower, PlayerId victim, double amount) implements Event {
}
