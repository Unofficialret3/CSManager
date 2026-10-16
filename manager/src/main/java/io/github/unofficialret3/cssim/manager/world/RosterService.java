package io.github.unofficialret3.cssim.manager.world;
import java.util.*;
/** The only writer of club registration and active selection; every method returns a new validated world. */
public final class RosterService {
    /** Stateless service. */
    private RosterService() { }
    /** Chooses the five active players and the caller from the club's registered players.
     * @param world current world
     * @param club club to change
     * @param order five distinct registered players in slot order
     * @param igl caller, one of the five
     * @return new world; displaced players stay registered on the bench
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club is unknown, a player is not registered with it, ids repeat or the caller is not active
     */
    public static WorldState setActive(WorldState world,ClubId club,List<CareerPlayerId> order,CareerPlayerId igl) {
        Objects.requireNonNull(igl);var old=world.club(club);order=List.copyOf(order);
        if(!old.registeredRoster().containsAll(order))throw new IllegalArgumentException("Active players must be registered with the club");
        return world.replaceClub(new Club(old.id(),old.name(),order,igl,old.registeredRoster()));
    }
    /** Registers a free agent with a club's bench.
     * @param world current world
     * @param club buying club
     * @param player known player with no club
     * @return new world with the player registered and not active
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the player is unknown or owned, or the club already has seven registered players
     */
    public static WorldState register(WorldState world,ClubId club,CareerPlayerId player) {
        world.player(player);var old=world.club(club);
        if(world.ownerOf(player).isPresent())throw new IllegalArgumentException("Player already belongs to a club");
        if(old.registeredRoster().size()>=Club.MAX_REGISTERED)throw new IllegalArgumentException("Club already has seven registered players");
        var registered=new ArrayList<>(old.registeredRoster());registered.add(player);
        return world.replaceClub(new Club(old.id(),old.name(),old.activeRoster(),old.designatedIgl(),registered));
    }
    /** Releases a bench player into free agency; the career identity is kept.
     * @param world current world
     * @param club releasing club
     * @param player registered non-active player
     * @return new world
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the player is not registered with the club or is currently active
     */
    public static WorldState release(WorldState world,ClubId club,CareerPlayerId player) {
        var old=world.club(club);Objects.requireNonNull(player);
        if(!old.registeredRoster().contains(player))throw new IllegalArgumentException("Player is not registered with the club");
        if(old.activeRoster().contains(player))throw new IllegalArgumentException("Replace an active player before releasing them");
        return removeRegistration(world,old,player);
    }
    /** Removes registration at a contract end or retirement, leaving the active slot as a visible repair place.
     * @param world current world
     * @param club former employer
     * @param player registered player whose entitlement ended
     * @return new world; the selection may now contain an unentitled slot that blocks match starts until replaced
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the player is not registered with the club
     */
    public static WorldState unregisterForRepair(WorldState world,ClubId club,CareerPlayerId player) {
        var old=world.club(club);Objects.requireNonNull(player);
        if(!old.registeredRoster().contains(player))throw new IllegalArgumentException("Player is not registered with the club");
        return removeRegistration(world,old,player);
    }
    /** Empties a club's registration and gives it a new name; the active slots stay as visible repair places and the identity is kept.
     * @param world current world
     * @param club club to dissolve
     * @param newName display name of the new team
     * @return new world in which nobody is registered with the club
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club is unknown or the name blank
     */
    public static WorldState dissolve(WorldState world,ClubId club,String newName) {
        var old=world.club(club);Objects.requireNonNull(newName);
        return world.replaceClub(new Club(old.id(),newName,old.activeRoster(),old.designatedIgl(),List.of()));
    }
    /** Lists active slots that are not registered with the club, in slot order.
     * @param world current world
     * @param club club to inspect
     * @return unentitled active players; empty when the selection can start a match as far as registration goes
     * @throws IllegalArgumentException if the club is unknown
     */
    public static List<CareerPlayerId> ineligibleActive(WorldState world,ClubId club) {
        var c=world.club(club);return c.activeRoster().stream().filter(p->!c.registeredRoster().contains(p)).toList();
    }
    /** Shared registration removal. */
    private static WorldState removeRegistration(WorldState world,Club old,CareerPlayerId player) {
        var registered=new ArrayList<>(old.registeredRoster());registered.remove(player);
        return world.replaceClub(new Club(old.id(),old.name(),old.activeRoster(),old.designatedIgl(),registered));
    }
}
