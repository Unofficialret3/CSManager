package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;

/**
 * Applied health damage, capped at the victim's health before the hit; no overkill.
 * @param tickIndex simulation tick
 * @param attacker damaging player
 * @param victim damaged player
 * @param amount actual health removed, including lethal damage
 * @param weapon weapon responsible
 */
public record Damage(int tickIndex, PlayerId attacker, PlayerId victim, double amount, WeaponDefinition weapon) implements Event { }
