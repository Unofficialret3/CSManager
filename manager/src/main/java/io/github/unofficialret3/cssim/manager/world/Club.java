package io.github.unofficialret3.cssim.manager.world;
import java.util.*;
/** Club identity, its registered players and its ordered active selection.
 * @param id club identity
 * @param name display name
 * @param activeRoster five distinct known career IDs in replay-relevant slot order; after a contract expiry it may temporarily hold unregistered repair slots
 * @param designatedIgl active caller identity
 * @param registeredRoster the club's registered players (0-7), the only source of ownership; bench players are registered but not active
 */
public record Club(ClubId id,String name,List<CareerPlayerId> activeRoster,CareerPlayerId designatedIgl,List<CareerPlayerId> registeredRoster) {
    /** Maximum registered players per club. */
    public static final int MAX_REGISTERED=7;
    /** Creates a club whose registered players are exactly its five starters.
     * @param id club identity
     * @param name display name
     * @param activeRoster five distinct career IDs in slot order
     * @param designatedIgl active caller identity
     * @throws NullPointerException if any input is null
     * @throws IllegalArgumentException if name, roster or caller is invalid
     */
    public Club(ClubId id,String name,List<CareerPlayerId> activeRoster,CareerPlayerId designatedIgl) { this(id,name,activeRoster,designatedIgl,activeRoster); }
    /** Copies and validates the rosters.
     * @throws NullPointerException if any input is null
     * @throws IllegalArgumentException if name, active roster, caller or registration list is invalid
     */
    public Club { Objects.requireNonNull(id);Objects.requireNonNull(name);Objects.requireNonNull(designatedIgl);activeRoster=List.copyOf(activeRoster);registeredRoster=List.copyOf(registeredRoster);
        if(name.isBlank()||activeRoster.size()!=5||activeRoster.stream().distinct().count()!=5||!activeRoster.contains(designatedIgl)
            ||registeredRoster.size()>MAX_REGISTERED||registeredRoster.stream().distinct().count()!=registeredRoster.size())throw new IllegalArgumentException("Invalid club roster"); }
}
