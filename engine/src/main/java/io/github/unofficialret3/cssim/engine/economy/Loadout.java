package io.github.unofficialret3.cssim.engine.economy;

import java.util.Objects;

/** Immutable owned equipment; blank firearm IDs denote empty slots.
 * Prices, side legality and ruleset capacities are checked by the ledger.
 * @param primary primary firearm ID or empty
 * @param secondary pistol ID or empty
 * @param armor remaining armor quantity
 * @param helmet helmet ownership
 * @param kit defuse-kit ownership
 * @param smokes remaining smoke count
 * @param flashes remaining flash count
 */
public record Loadout(String primary,String secondary,int armor,boolean helmet,boolean kit,int smokes,int flashes) {
    /** Validates basic shape without assuming a particular ruleset.
     * @throws NullPointerException if a weapon ID is null
     * @throws IllegalArgumentException if a quantity is negative
     */
    public Loadout {
        Objects.requireNonNull(primary);Objects.requireNonNull(secondary);
        if(armor<0||smokes<0||flashes<0) throw new IllegalArgumentException("Negative equipment quantity");
    }
}
