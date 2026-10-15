package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.Objects;
/** A club's paid coach; the only way a coach influences development.
 * @param id stable contract identity
 * @param club employer
 * @param coachId candidate identity
 * @param startWeek first absolute week, inclusive
 * @param endWeek first absolute week without the contract, exclusive
 * @param weeklyCents wage per week in cents, positive
 */
public record CoachContract(String id,ClubId club,String coachId,int startWeek,int endWeek,long weeklyCents) {
    /** Validates identity, range and wage.
     * @throws NullPointerException if the club is null
     * @throws IllegalArgumentException for blank ids, start below one, an empty range or a non-positive wage
     */
    public CoachContract {
        Objects.requireNonNull(club);
        if(id==null||id.isBlank()||coachId==null||coachId.isBlank()||startWeek<1||endWeek<=startWeek||weeklyCents<=0)throw new IllegalArgumentException("Invalid coach contract");
    }
    /** Tells whether the contract pays and acts in a week.
     * @param absoluteWeek career week
     * @return true if {@code startWeek <= week < endWeek}
     */
    public boolean effectiveAt(int absoluteWeek) { return startWeek<=absoluteWeek&&absoluteWeek<endWeek; }
    /** Tells whether the ranges share a week.
     * @param other contract to compare
     * @return true on overlap
     */
    public boolean overlaps(CoachContract other) { return startWeek<other.endWeek&&other.startWeek<endWeek; }
}
