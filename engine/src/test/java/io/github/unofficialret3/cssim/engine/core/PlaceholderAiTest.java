package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderAiTest {

    private static GridMap wideOpenMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 20,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": null },
                  "zones": ["%s"]
                }
                """.formatted(".".repeat(20), ".".repeat(20));
        return GridMapLoader.load(json);
    }

    private static Player player(GridMap map, int id, GridPosition at) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), Side.T, mover, Attributes.AVERAGE);
    }

    private static RoundState round(GridMap map, List<Player> players) {
        RoundRules rules = new RoundRules(1000, 10, 10, 10, List.of());
        return new RoundState(rules, map, players, players.get(0).id());
    }

    @Test
    void commandsCycleGoAGoBHoldInRosterOrderDeterministically() {
        GridMap map = wideOpenMap();
        List<Player> players = List.of(
                player(map, 1, new GridPosition(0, 0)),
                player(map, 2, new GridPosition(1, 0)),
                player(map, 3, new GridPosition(2, 0)),
                player(map, 4, new GridPosition(3, 0)));
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(10, 0), new GridPosition(15, 0));
        RoundState round = round(map, players);

        // player 1 -> GO_A (moves toward x=10), player 3 -> HOLD (stays put),
        // player 4 -> GO_A again (cycle repeats) - verified indirectly via movement below.
        for (int i = 0; i < 5; i++) {
            ai.advanceOneTick(round);
        }

        assertTrue(players.get(0).mover().position().x() > map.cellCenter(new GridPosition(0, 0)).x(),
                "GO_A player (index 0) should have moved toward site A");
        assertEquals(map.cellCenter(new GridPosition(2, 0)), players.get(2).mover().position(),
                "HOLD player (index 2) should not have moved");
        assertTrue(players.get(3).mover().position().x() > map.cellCenter(new GridPosition(3, 0)).x(),
                "second GO_A player (index 3, cycle repeats) should have moved toward site A");
    }

    @Test
    void holdPlayerNeverMoves() {
        GridMap map = wideOpenMap();
        List<Player> players = List.of(
                player(map, 1, new GridPosition(0, 0)),
                player(map, 2, new GridPosition(1, 0)),
                player(map, 3, new GridPosition(2, 0)));
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(10, 0), new GridPosition(15, 0));
        RoundState round = round(map, players);
        var holdPlayer = players.get(2);
        var startPosition = holdPlayer.mover().position();

        for (int i = 0; i < 20; i++) {
            ai.advanceOneTick(round);
        }

        assertEquals(startPosition, holdPlayer.mover().position());
    }

    @Test
    void deadPlayerIsSkippedAndNeverMoves() {
        GridMap map = wideOpenMap();
        List<Player> players = List.of(
                player(map, 1, new GridPosition(0, 0)),
                player(map, 2, new GridPosition(1, 0)));
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(10, 0), new GridPosition(15, 0));
        RoundState round = round(map, players);
        var goAPlayer = players.get(0);
        goAPlayer.kill();
        var positionAtDeath = goAPlayer.mover().position();

        for (int i = 0; i < 10; i++) {
            ai.advanceOneTick(round);
        }

        assertEquals(positionAtDeath, goAPlayer.mover().position());
    }

    @Test
    void facingDefaultsToZeroAndUpdatesOnlyWhenMoving() {
        GridMap map = wideOpenMap();
        List<Player> players = List.of(
                player(map, 1, new GridPosition(0, 0)), // GO_A - will move east, facing -> 0 (already east)
                player(map, 2, new GridPosition(5, 0))); // GO_B - target is west of it, facing -> 180
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(10, 0), new GridPosition(0, 0));
        RoundState round = round(map, players);

        assertEquals(0.0, ai.facingDegrees(players.get(0).id()));
        assertEquals(0.0, ai.facingDegrees(players.get(1).id()));

        ai.advanceOneTick(round);

        assertEquals(0.0, ai.facingDegrees(players.get(0).id())); // moved east, still facing east
        assertEquals(180.0, ai.facingDegrees(players.get(1).id()), 1e-6); // moved west toward site B
    }
}
