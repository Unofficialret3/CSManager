package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import java.util.Objects;

/** One authored purchase; prices are computed from rules and never supplied by the caller.
 * @param payer player whose balance is debited
 * @param recipient owner of the purchased item
 * @param kind item type
 * @param weaponId catalog ID for WEAPON, empty for other kinds
 */
public record Purchase(PlayerId payer,PlayerId recipient,Kind kind,String weaponId) {
    /** Supported buy items; unsupported grenades are deliberately unrepresentable. */
    public enum Kind {
        /** Catalog firearm, replace same slot without refund. */ WEAPON,
        /** Full armor, retaining existing helmet. */ KEVLAR,
        /** Armor/helmet package or full-armor helmet upgrade. */ HELMET,
        /** CT-only defuse kit. */ KIT,
        /** One smoke grenade. */ SMOKE,
        /** One flashbang. */ FLASH
    }
    /** Validates the purchase request's shape.
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the firearm ID disagrees with kind
     */
    public Purchase {
        Objects.requireNonNull(payer);Objects.requireNonNull(recipient);Objects.requireNonNull(kind);Objects.requireNonNull(weaponId);
        if((kind==Kind.WEAPON)==weaponId.isBlank()) throw new IllegalArgumentException("Weapon ID must match purchase kind");
    }
}
