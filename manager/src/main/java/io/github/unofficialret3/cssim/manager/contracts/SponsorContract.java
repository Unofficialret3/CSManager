package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.Objects;
/** A club's sponsor: fixed weekly income, independent of placement, valid for a number of weeks.
 * @param id stable contract identity
 * @param club sponsored club
 * @param startWeek first absolute week, inclusive
 * @param endWeek first absolute week without the contract, exclusive
 * @param weeklyCents income per week in cents, positive
 * @param signedRankTenths the club's ranking position when signed, in tenths (tied clubs share the average position)
 */
public record SponsorContract(String id,ClubId club,int startWeek,int endWeek,long weeklyCents,int signedRankTenths) {
    /** Validates identity, range and income.
     * @throws NullPointerException if the club is null
     * @throws IllegalArgumentException for a blank id, start below one, an empty range, a non-positive income or a rank below one
     */
    public SponsorContract { Objects.requireNonNull(club);if(id==null||id.isBlank()||startWeek<1||endWeek<=startWeek||weeklyCents<=0||signedRankTenths<10)throw new IllegalArgumentException("Invalid sponsor contract"); }
    /** Tells whether the sponsor pays in a week.
     * @param absoluteWeek career week
     * @return true if {@code startWeek <= week < endWeek}
     */
    public boolean effectiveAt(int absoluteWeek) { return startWeek<=absoluteWeek&&absoluteWeek<endWeek; }
}
