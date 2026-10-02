package io.github.unofficialret3.cssim.engine.core;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-only state immediately before one expected landed firearm hit applies health damage.
 * This diagnostic is outside the event/replay stream and is not a physical shot count.
 *
 * @param tickIndex enclosing simulation interval
 * @param offsetMs firing offset within the 100-ms interval
 * @param shooter acting player
 * @param target player receiving damage
 * @param targetSide target's current side
 * @param armor physical armor before consumption, absent without an economic loadout
 * @param healthDamage applied health damage, capped by remaining health
 * @param targetSeesShooter whether the living target currently has direct sight of the shooter
 * @param supportingTeammates living target-side teammates with direct sight of the shooter,
 *                            in ascending player-ID order
 */
public record CombatImpactObservation(int tickIndex, double offsetMs, PlayerId shooter,
        PlayerId target, Side targetSide, Optional<Armor> armor, double healthDamage,
        boolean targetSeesShooter, List<PlayerId> supportingTeammates) {
    /**
     * Validates quantities and copies supporting identities.
     * @throws NullPointerException if an identity, side, armor option or support list is null
     * @throws IllegalArgumentException if time/damage is invalid or support IDs are unordered,
     *                                  repeated, or include the shooter or target
     */
    public CombatImpactObservation {
        Objects.requireNonNull(shooter, "shooter");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(targetSide, "targetSide");
        Objects.requireNonNull(armor, "armor");
        supportingTeammates = List.copyOf(supportingTeammates);
        if (tickIndex < 0 || !Double.isFinite(offsetMs) || offsetMs < 0 || offsetMs >= Engine.TICK_MS
                || !Double.isFinite(healthDamage) || healthDamage < 0 || shooter.equals(target)) {
            throw new IllegalArgumentException("Invalid impact time, damage or identities");
        }
        for (int i = 0; i < supportingTeammates.size(); i++) {
            var id = supportingTeammates.get(i);
            if (id.equals(shooter) || id.equals(target)
                    || i > 0 && supportingTeammates.get(i - 1).value() >= id.value()) {
                throw new IllegalArgumentException("Supporting players must be distinct and ordered");
            }
        }
    }

    /**
     * Physical armor at this impact, before the scheduler consumes it.
     * @param before remaining armor before the hit
     * @param helmet helmet ownership at the hit
     * @param used armor consumed by this hit
     */
    public record Armor(int before, boolean helmet, int used) {
        /**
         * Validates bounded consumption.
         * @throws IllegalArgumentException if armor is negative or consumption exceeds remaining armor
         */
        public Armor {
            if (before < 0 || used < 0 || used > before) {
                throw new IllegalArgumentException("Invalid impact armor quantities");
            }
        }
    }
}
