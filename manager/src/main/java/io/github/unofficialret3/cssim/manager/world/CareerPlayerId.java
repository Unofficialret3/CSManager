package io.github.unofficialret3.cssim.manager.world;
import java.util.Objects;
/** Stable career identity, independent of match-local IDs.
 * @param value nonblank identity
 */
public record CareerPlayerId(String value) implements Comparable<CareerPlayerId> {
    /** Validates the identity.
     * @throws NullPointerException if value is null
     * @throws IllegalArgumentException if value is blank or contains control characters
     */
    public CareerPlayerId { Objects.requireNonNull(value); if(value.isBlank() || value.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("Invalid identity"); }
    /** Orders identities canonically.
     * @param other identity to compare
     * @return lexical comparison
     * @throws NullPointerException if other is null
     */
    @Override public int compareTo(CareerPlayerId other) { return value.compareTo(other.value); }
}
