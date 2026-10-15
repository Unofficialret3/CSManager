package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.Objects;
/** One weekly wage a club owes, for a player or a staff member; the only wage type finance reads.
 * @param payeeId stable identity of the paid person, a career player ID or a coach ID
 * @param club paying club
 * @param weeklyCents wage per week in cents, positive
 */
public record WageObligation(String payeeId,ClubId club,long weeklyCents) {
    /** Validates the obligation.
     * @throws NullPointerException if the club is null
     * @throws IllegalArgumentException if the payee is blank or the wage not positive
     */
    public WageObligation { Objects.requireNonNull(club);if(payeeId==null||payeeId.isBlank()||weeklyCents<=0)throw new IllegalArgumentException("Invalid wage obligation"); }
}
