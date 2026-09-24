package io.github.unofficialret3.cssim.engine.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Validated identity and map-content foundation for J's full-match lifecycle.
 * Not yet an executable full-match mode; buy rules and lifecycle wiring follow in J.
 * The map pool and every round's player order are explicit and replay-affecting.
 * @param teamA first persistent team and its roster-slot order
 * @param teamB second persistent team and its roster-slot order
 * @param mapPool ordered unique map templates, not a veto result
 * @param format lifecycle bounds
 */
public record FullMatchSetup(TeamRoster teamA, TeamRoster teamB,
        List<RoundSetup> mapPool, MatchFormat format) {
    /** Validates identities, map uniqueness and stable player content across maps.
     * @throws NullPointerException if any input or map is null
     * @throws IllegalArgumentException for overlapping rosters, insufficient/duplicate maps,
     *         mismatched player order/content or split-team side assignments
     */
    public FullMatchSetup {
        Objects.requireNonNull(teamA, "teamA");
        Objects.requireNonNull(teamB, "teamB");
        Objects.requireNonNull(format, "format");
        mapPool = List.copyOf(mapPool);
        if (teamA.id().equals(teamB.id())) throw new IllegalArgumentException("Teams must differ");
        for (PlayerId player : teamA.players()) if (teamB.players().contains(player))
            throw new IllegalArgumentException("Player belongs to both teams: " + player);
        if (mapPool.size() < format.bestOf()) throw new IllegalArgumentException("Insufficient maps");
        List<PlayerId> order = new ArrayList<>(teamA.players());
        order.addAll(teamB.players());
        for (int i = 0; i < mapPool.size(); i++) {
            RoundSetup map = mapPool.get(i);
            for (int j = 0; j < i; j++) if (mapPool.get(j).map().mapId().equals(map.map().mapId()))
                throw new IllegalArgumentException("Duplicate map: " + map.map().mapId());
            if (!map.players().stream().map(RoundSetup.PlayerSetup::id).toList().equals(order))
                throw new IllegalArgumentException("Map players must follow team A then team B roster order");
            Side a = map.players().get(0).side();
            for (int slot = 0; slot < 10; slot++) {
                var player = map.players().get(slot);
                if ((slot < 5) != (player.side() == a))
                    throw new IllegalArgumentException("A team cannot occupy both sides");
                var original = mapPool.get(0).players().get(slot);
                if (!player.attributes().equals(original.attributes())
                        || !player.disposition().equals(original.disposition())
                        || player.isDesignatedIgl() != original.isDesignatedIgl())
                    throw new IllegalArgumentException("Player content changes between maps: " + player.id());
            }
            for (PlayerId id : map.roleAssignments().keySet()) if (!order.contains(id))
                throw new IllegalArgumentException("Unknown role owner: " + id);
            for (PlayerId id : map.gameplanZoneObjectives().keySet()) if (!order.contains(id))
                throw new IllegalArgumentException("Unknown objective owner: " + id);
            map.tactics().validate(map);
        }
    }
    /** Resolves the template's initial side assignment without changing player order.
     * @param mapIndex zero-based pool index
     * @return persistent team assignment for this template
     * @throws IndexOutOfBoundsException if mapIndex is outside the pool
     */
    public SideAssignment initialSides(int mapIndex) {
        return mapPool.get(mapIndex).players().get(0).side() == Side.T
                ? new SideAssignment(teamA.id(), teamB.id()) : new SideAssignment(teamB.id(), teamA.id());
    }
}
