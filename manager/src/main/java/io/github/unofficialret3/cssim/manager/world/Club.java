package io.github.unofficialret3.cssim.manager.world;
import java.util.*;
/** Club identity and its ordered active roster.
 * @param id club identity
 * @param name display name
 * @param activeRoster five distinct career IDs in replay-relevant slot order
 * @param designatedIgl active caller identity
 */
public record Club(ClubId id,String name,List<CareerPlayerId> activeRoster,CareerPlayerId designatedIgl) {
    /** Copies and validates the active roster.
     * @throws NullPointerException if any input is null
     * @throws IllegalArgumentException if name, roster or caller is invalid
     */
    public Club { Objects.requireNonNull(id);Objects.requireNonNull(name);Objects.requireNonNull(designatedIgl);activeRoster=List.copyOf(activeRoster);
        if(name.isBlank()||activeRoster.size()!=5||activeRoster.stream().distinct().count()!=5||!activeRoster.contains(designatedIgl))throw new IllegalArgumentException("Invalid club roster"); }
}
