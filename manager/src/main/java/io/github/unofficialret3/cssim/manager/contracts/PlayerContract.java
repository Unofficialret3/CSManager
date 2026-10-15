package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.Objects;
/** One player's paid employment at one club; the single source of player wages.
 * @param id stable contract identity
 * @param player employed career
 * @param club employer
 * @param startWeek first absolute week of employment, inclusive
 * @param endWeek first absolute week without employment, exclusive
 * @param weeklyCents wage per week in cents, positive
 */
public record PlayerContract(String id,CareerPlayerId player,ClubId club,int startWeek,int endWeek,long weeklyCents) {
    /** Validates identity, range and wage.
     * @throws NullPointerException if a reference is null
     * @throws IllegalArgumentException for a blank id, start below one, an empty range or a non-positive wage
     */
    public PlayerContract {
        Objects.requireNonNull(player);Objects.requireNonNull(club);
        if(id==null||id.isBlank()||startWeek<1||endWeek<=startWeek||weeklyCents<=0)throw new IllegalArgumentException("Invalid player contract");
    }
    /** Tells whether the contract pays and entitles in a week.
     * @param absoluteWeek career week
     * @return true if {@code startWeek <= week < endWeek}
     */
    public boolean effectiveAt(int absoluteWeek) { return startWeek<=absoluteWeek&&absoluteWeek<endWeek; }
    /** Tells whether the range overlaps another contract's range.
     * @param other contract to compare
     * @return true if both cover at least one common week
     */
    public boolean overlaps(PlayerContract other) { return startWeek<other.endWeek&&other.startWeek<endWeek; }
}
