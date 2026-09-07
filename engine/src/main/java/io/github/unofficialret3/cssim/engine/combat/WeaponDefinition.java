package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.List;
import java.util.Objects;

/**
 * Immutable firearm input data; does not resolve shots, armor depletion or duels.
 * Purchase restrictions do not prohibit using a weapon picked up from the other side.
 *
 * @param id stable lowercase identifier matching [a-z][a-z0-9_]*
 * @param name display name
 * @param category firearm category
 * @param purchaseSides sides allowed to buy this weapon, in data order
 * @param price purchase cost in game dollars
 * @param baseDamage unarmored base damage per bullet before hitgroup and distance
 * @param armorPenetration fraction of damage retained against sufficient armor (0–1),
 *                         not the raw vdata armor-ratio field or a wall-penetration value
 * @param rangeModifier damage retained per 500 game units (0–1, excluding zero);
 *                      eventual distance scaling is pow(rangeModifier, distance / 500)
 * @param headshotMultiplier weapon-specific head hitgroup multiplier
 * @param roundsPerMinute nominal default-mode fire rate; source-rounded, not a burst
 *                        rate or a model of charge-up/aim/reload delays
 */
public record WeaponDefinition(String id, String name, WeaponCategory category,
                               List<Side> purchaseSides, int price, double baseDamage,
                               double armorPenetration, double rangeModifier,
                               double headshotMultiplier, double roundsPerMinute) {
    /**
     * Validates a firearm and defensively copies its purchase sides.
     * @param id stable identifier
     * @param name nonblank display name
     * @param category firearm category
     * @param purchaseSides nonempty list of distinct purchase sides
     * @param price nonnegative integer purchase cost
     * @param baseDamage finite positive bullet damage
     * @param armorPenetration finite fraction in [0, 1]
     * @param rangeModifier finite fraction in (0, 1]
     * @param headshotMultiplier finite positive headshot multiplier
     * @param roundsPerMinute finite positive nominal fire rate
     * @throws NullPointerException if a reference or a purchase-side entry is null
     * @throws IllegalArgumentException if any value is outside its documented domain
     */
    public WeaponDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(category, "category");
        purchaseSides = List.copyOf(purchaseSides);
        if (!id.matches("[a-z][a-z0-9_]*") || name.isBlank()) {
            throw new IllegalArgumentException("Weapon id must be stable lowercase text and name must be nonblank");
        }
        if (purchaseSides.isEmpty() || purchaseSides.size() > Side.values().length
                || (purchaseSides.size() == 2 && purchaseSides.get(0) == purchaseSides.get(1))) {
            throw new IllegalArgumentException("purchaseSides must be nonempty and distinct");
        }
        if (price < 0) throw new IllegalArgumentException("price must be nonnegative");
        positive("baseDamage", baseDamage);
        positive("headshotMultiplier", headshotMultiplier);
        positive("roundsPerMinute", roundsPerMinute);
        if (!Double.isFinite(armorPenetration) || armorPenetration < 0 || armorPenetration > 1) {
            throw new IllegalArgumentException("armorPenetration must be a fraction in [0, 1]");
        }
        if (!Double.isFinite(rangeModifier) || rangeModifier <= 0 || rangeModifier > 1) {
            throw new IllegalArgumentException("rangeModifier must be a fraction in (0, 1]");
        }
    }

    private static void positive(String field, double value) {
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException(field + " must be finite and positive");
        }
    }
}
