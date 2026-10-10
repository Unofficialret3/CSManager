package io.github.unofficialret3.cssim.manager.world;
import java.util.*;
/** Validated immutable eight-club prototype world.
 * @param clubs eight clubs in explicit order
 * @param players forty uniquely owned active players
 */
public record WorldState(List<Club> clubs,List<CareerPlayer> players) {
    /** Copies and validates membership and ownership.
     * @throws NullPointerException if any input is null
     * @throws IllegalArgumentException for wrong counts, duplicate or unresolved identities
     */
    public WorldState {
        clubs=List.copyOf(clubs);players=List.copyOf(players);
        if(clubs.size()!=8||players.size()!=40||clubs.stream().map(Club::id).distinct().count()!=8||players.stream().map(CareerPlayer::id).distinct().count()!=40)throw new IllegalArgumentException("World needs eight unique clubs and forty players");
        var roster=clubs.stream().flatMap(c->c.activeRoster().stream()).toList();
        if(roster.stream().distinct().count()!=40||!roster.containsAll(players.stream().map(CareerPlayer::id).toList()))throw new IllegalArgumentException("Every player must belong to exactly one club");
    }
    /** Replaces one club's roster order and caller while keeping its player set.
     * @param replacement club with the same identity and the same five players
     * @return new world
     * @throws IllegalArgumentException if the club is unknown or its player set changes
     */
    public WorldState withClub(Club replacement) {
        var old=club(replacement.id());
        if(!new HashSet<>(old.activeRoster()).equals(new HashSet<>(replacement.activeRoster())))throw new IllegalArgumentException("Lineup must keep the same players");
        return new WorldState(clubs.stream().map(c->c.id().equals(replacement.id())?replacement:c).toList(),players);
    }
    /** Resolves a club.
     * @param id career club ID
     * @return club data
     * @throws IllegalArgumentException if unknown
     * @throws NullPointerException if id is null
     */
    public Club club(ClubId id) { Objects.requireNonNull(id);return clubs.stream().filter(c->c.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown club: "+id)); }
    /** Resolves a player.
     * @param id career player ID
     * @return player data
     * @throws IllegalArgumentException if unknown
     * @throws NullPointerException if id is null
     */
    public CareerPlayer player(CareerPlayerId id) { Objects.requireNonNull(id);return players.stream().filter(p->p.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown player: "+id)); }
}
