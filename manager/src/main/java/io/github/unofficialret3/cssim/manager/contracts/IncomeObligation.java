package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.Objects;
/** One weekly income a club receives, the counterpart of {@link WageObligation}.
 * @param sourceId stable identity of the paying contract
 * @param club receiving club
 * @param weeklyCents income per week in cents, positive
 */
public record IncomeObligation(String sourceId,ClubId club,long weeklyCents) {
    /** Validates the income.
     * @throws NullPointerException if the club is null
     * @throws IllegalArgumentException if the source is blank or the income not positive
     */
    public IncomeObligation { Objects.requireNonNull(club);if(sourceId==null||sourceId.isBlank()||weeklyCents<=0)throw new IllegalArgumentException("Invalid income obligation"); }
}
