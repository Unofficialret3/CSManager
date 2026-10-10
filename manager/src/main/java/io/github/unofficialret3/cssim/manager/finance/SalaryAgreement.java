package io.github.unofficialret3.cssim.manager.finance;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.Objects;
/** Standing weekly wage obligation of one club for one player.
 * @param player paid player
 * @param club paying club
 * @param weeklyCents wage per week in cents
 */
public record SalaryAgreement(CareerPlayerId player,ClubId club,long weeklyCents) {
    /** Validates the obligation.
     * @throws NullPointerException if an identity is null
     * @throws IllegalArgumentException if the wage is not positive
     */
    public SalaryAgreement { Objects.requireNonNull(player);Objects.requireNonNull(club);if(weeklyCents<=0)throw new IllegalArgumentException("Wage must be positive"); }
}
