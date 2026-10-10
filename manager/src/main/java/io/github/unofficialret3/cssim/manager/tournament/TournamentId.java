package io.github.unofficialret3.cssim.manager.tournament;
import java.util.Objects;
/** Stable prototype calendar identity.
 * @param value nonblank identity
 */
public record TournamentId(String value) {
    /** Validates the identity.
     * @throws NullPointerException if value is null
     * @throws IllegalArgumentException if value is blank
     */
    public TournamentId { Objects.requireNonNull(value);if(value.isBlank())throw new IllegalArgumentException("Blank identity"); }
}
