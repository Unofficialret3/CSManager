package io.github.unofficialret3.cssim.manager.world;
/** A career that has left the game; the identity stays in the central register so history never loses its owner.
 * @param player career identity
 * @param week absolute week of the departure
 * @param reason short human-readable reason
 */
public record Retirement(CareerPlayerId player,int week,String reason) {
    /** Validates the record.
     * @throws NullPointerException if the player is null
     * @throws IllegalArgumentException if the week is not positive or the reason blank
     */
    public Retirement { java.util.Objects.requireNonNull(player);if(week<1||reason==null||reason.isBlank())throw new IllegalArgumentException("Invalid retirement"); }
}
