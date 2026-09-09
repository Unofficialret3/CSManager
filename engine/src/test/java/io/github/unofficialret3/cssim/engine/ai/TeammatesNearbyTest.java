package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Direct tests for {@link TeammatesNearby}, the conditional-gate sibling of
 *  {@code TeamCommitmentConsideration} (bucket 1's scored answer to the same "am I
 *  backed up" question). */
class TeammatesNearbyTest {
    private static final ZoneId ZONE = new ZoneId("A_SITE");
    private static final ZoneId OTHER = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"teammates_nearby_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    private static TacticalContext ctxWithTeammatesAt(GridMap map, int... teammateCells) {
        Player self = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        var players = new java.util.ArrayList<Player>();
        players.add(self);
        int nextId = 2;
        for (int cell : teammateCells) {
            players.add(new Player(new PlayerId(nextId++), Side.T, new Mover(map, map.cellCenter(new GridPosition(cell, 0)), 200), Attributes.AVERAGE));
        }
        players.add(new Player(new PlayerId(99), Side.CT, new Mover(map, map.cellCenter(new GridPosition(3, 0)), 200), Attributes.AVERAGE));
        var rules = new RoundRules(1000, 5, 5, 400, List.of(ZONE, OTHER));
        RoundState round = new RoundState(rules, map, players, self.id());
        return new TacticalContext(self, round, map, null, 0);
    }

    @Test
    void falseWithNoTeammatesNearby() {
        GridMap map = twoZoneMap();
        TacticalContext ctx = ctxWithTeammatesAt(map);
        assertFalse(new TeammatesNearby(1).holds(ctx, RoleAssignment.pinnedTo(new Role("R", List.of()), ZONE)));
    }

    @Test
    void trueWhenEnoughTeammatesShareTheCurrentZone() {
        GridMap map = twoZoneMap();
        TacticalContext ctx = ctxWithTeammatesAt(map, 0, 1); // both in ZONE (cells 0-1)
        assertTrue(new TeammatesNearby(2).holds(ctx, RoleAssignment.pinnedTo(new Role("R", List.of()), ZONE)));
        assertFalse(new TeammatesNearby(3).holds(ctx, RoleAssignment.pinnedTo(new Role("R", List.of()), ZONE)), "only 2 are actually nearby");
    }

    @Test
    void teammatesInAnotherZoneDontCount() {
        GridMap map = twoZoneMap();
        TacticalContext ctx = ctxWithTeammatesAt(map, 2); // OTHER zone (cells 2-3)
        assertFalse(new TeammatesNearby(1).holds(ctx, RoleAssignment.pinnedTo(new Role("R", List.of()), ZONE)));
    }
}
