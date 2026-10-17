package io.github.unofficialret3.cssim.manager.world;
import java.util.*;
/** Validated immutable world of at least eight clubs (eight in the legacy card, fifty in the large world) with a central register of every known career, including free agents.
 * @param clubs clubs in explicit order
 * @param players at least forty uniquely identified careers; ownership derives only from the clubs' registered rosters
 */
public record WorldState(List<Club> clubs,List<CareerPlayer> players) {
    /** Copies and validates membership and ownership.
     * @throws NullPointerException if any input is null
     * @throws IllegalArgumentException for wrong counts, duplicate, unknown or doubly registered identities
     */
    public WorldState {
        clubs=List.copyOf(clubs);players=List.copyOf(players);
        if(clubs.size()<8||players.size()<40||clubs.stream().map(Club::id).distinct().count()!=clubs.size()||players.stream().map(CareerPlayer::id).distinct().count()!=players.size())throw new IllegalArgumentException("World needs eight unique clubs and at least forty unique players");
        var known=new TreeSet<CareerPlayerId>(players.stream().map(CareerPlayer::id).toList());
        var registered=clubs.stream().flatMap(c->c.registeredRoster().stream()).toList();
        if(registered.stream().distinct().count()!=registered.size()||!known.containsAll(registered))throw new IllegalArgumentException("Every registered player must be known and belong to exactly one club");
        if(clubs.stream().anyMatch(c->!known.containsAll(c.activeRoster())))throw new IllegalArgumentException("Active selection contains an unknown player");
    }
    /** Replaces one club's lineup order and caller while keeping its players and registration.
     * @param replacement club with the same identity, the same five active players and the same registered set
     * @return new world
     * @throws IllegalArgumentException if the club is unknown or its player or registration set changes
     */
    public WorldState withClub(Club replacement) {
        var old=club(replacement.id());
        if(!new HashSet<>(old.activeRoster()).equals(new HashSet<>(replacement.activeRoster()))||!new HashSet<>(old.registeredRoster()).equals(new HashSet<>(replacement.registeredRoster())))throw new IllegalArgumentException("Lineup must keep the same players");
        return replaceClub(replacement);
    }
    /** Replaces one club wholesale; restricted to {@link RosterService}, which owns every ownership change.
     * @param replacement club with an existing identity
     * @return validated new world
     * @throws IllegalArgumentException if the club is unknown or ownership becomes inconsistent
     */
    WorldState replaceClub(Club replacement) {
        club(replacement.id());
        return new WorldState(clubs.stream().map(c->c.id().equals(replacement.id())?replacement:c).toList(),players);
    }
    /** Adds new careers to the central register without touching any club.
     * @param added new players with identities not yet known
     * @return validated new world
     * @throws NullPointerException if added is null
     * @throws IllegalArgumentException if an identity already exists
     */
    public WorldState withAdditionalPlayers(List<CareerPlayer> added) {
        var all=new ArrayList<>(players);all.addAll(added);return new WorldState(clubs,all);
    }
    /** Finds the club a player is registered with.
     * @param player career identity
     * @return owning club, empty for a free agent or unknown identity
     * @throws NullPointerException if player is null
     */
    public Optional<ClubId> ownerOf(CareerPlayerId player) { Objects.requireNonNull(player);return clubs.stream().filter(c->c.registeredRoster().contains(player)).map(Club::id).findFirst(); }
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
