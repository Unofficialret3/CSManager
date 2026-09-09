package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PerceptionTest {

    private static final ZoneId LEFT = new ZoneId("LEFT");
    private static final ZoneId RIGHT = new ZoneId("RIGHT");

    /** Cells 0-4 are zone LEFT, cells 5-9 are zone RIGHT; cell 10 has no zone at all. */
    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 11,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["..........."],
                  "zoneLegend": { "L": "LEFT", "R": "RIGHT", ".": null },
                  "zones": ["LLLLLRRRRR."]
                }
                """);
    }

    private static Player player(GridMap map, int id, Side side, int x) {
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(x, 0)), 100.0);
        return new Player(new PlayerId(id), side, mover, Attributes.AVERAGE);
    }

    private static Map<PlayerId, BeliefState> beliefsFor(Player... players) {
        Map<PlayerId, BeliefState> beliefs = new LinkedHashMap<>();
        for (Player player : players) {
            beliefs.put(player.id(), new BeliefState());
        }
        return beliefs;
    }

    @Test
    void recordSightUpdatesBothSidesWithFullConfidence() {
        GridMap map = twoZoneMap();
        Player t = player(map, 1, Side.T, 2);
        Player ct = player(map, 2, Side.CT, 7);
        Map<PlayerId, BeliefState> beliefs = beliefsFor(t, ct);

        Perception.recordSight(beliefs, t, ct, map, 42);

        EnemyBelief tBelief = beliefs.get(t.id()).beliefAbout(ct.id()).orElseThrow();
        assertEquals(RIGHT, tBelief.lastKnownZone());
        assertEquals(42, tBelief.lastUpdatedTick());
        assertEquals(Perception.SIGHT_CONFIDENCE, tBelief.confidence());
        assertEquals(InfoSource.SIGHT, tBelief.source());

        EnemyBelief ctBelief = beliefs.get(ct.id()).beliefAbout(t.id()).orElseThrow();
        assertEquals(LEFT, ctBelief.lastKnownZone());
    }

    @Test
    void recordSightSkipsOnlyTheDirectionWhereTheTargetIsUnzoned() {
        GridMap map = twoZoneMap();
        Player t = player(map, 1, Side.T, 2);
        Player unzoned = player(map, 2, Side.CT, 10);
        Map<PlayerId, BeliefState> beliefs = beliefsFor(t, unzoned);

        Perception.recordSight(beliefs, t, unzoned, map, 0);

        // Nobody can form a belief about the unzoned player's position - there's no
        // zone-granularity information to give. That doesn't block the other direction:
        // the unzoned player still sees t standing in a real zone.
        assertTrue(beliefs.get(t.id()).beliefAbout(unzoned.id()).isEmpty());
        assertTrue(beliefs.get(unzoned.id()).beliefAbout(t.id()).isPresent());
    }

    @Test
    void recordSoundOnlyReachesListenersWithinRadius() {
        GridMap map = twoZoneMap();
        Player source = player(map, 1, Side.T, 0);
        Player near = player(map, 2, Side.CT, 1);
        Player far = player(map, 3, Side.CT, 9);
        Map<PlayerId, BeliefState> beliefs = beliefsFor(source, near, far);

        Perception.recordSound(beliefs, source, List.of(near, far), map, 2, 0.5, 5);

        EnemyBelief nearBelief = beliefs.get(near.id()).beliefAbout(source.id()).orElseThrow();
        assertEquals(LEFT, nearBelief.lastKnownZone());
        assertEquals(0.5, nearBelief.confidence());
        assertEquals(InfoSource.SOUND, nearBelief.source());
        assertTrue(beliefs.get(far.id()).beliefAbout(source.id()).isEmpty());
    }

    @Test
    void recordSoundDoesNothingWhenTheSourceIsUnzoned() {
        GridMap map = twoZoneMap();
        Player source = player(map, 1, Side.T, 10);
        Player listener = player(map, 2, Side.CT, 10);
        Map<PlayerId, BeliefState> beliefs = beliefsFor(source, listener);

        Perception.recordSound(beliefs, source, List.of(listener), map, 5, 0.5, 0);

        assertTrue(beliefs.get(listener.id()).beliefAbout(source.id()).isEmpty());
    }

    @Test
    void recordDeathOnlyUpdatesTheGivenTeammates() {
        GridMap map = twoZoneMap();
        Player killer = player(map, 1, Side.T, 2);
        Player informedTeammate = player(map, 2, Side.CT, 6);
        Player uninvolvedPlayer = player(map, 3, Side.CT, 8);
        Map<PlayerId, BeliefState> beliefs = beliefsFor(killer, informedTeammate, uninvolvedPlayer);

        Perception.recordDeath(beliefs, killer, List.of(informedTeammate), map, 7);

        EnemyBelief belief = beliefs.get(informedTeammate.id()).beliefAbout(killer.id()).orElseThrow();
        assertEquals(LEFT, belief.lastKnownZone());
        assertEquals(7, belief.lastUpdatedTick());
        assertEquals(Perception.DEATH_INFO_CONFIDENCE, belief.confidence());
        assertEquals(InfoSource.DEATH_INFO, belief.source());
        assertTrue(beliefs.get(uninvolvedPlayer.id()).beliefAbout(killer.id()).isEmpty());
    }

    @Test
    void zoneOfReturnsNullOutsideAnyZone() {
        GridMap map = twoZoneMap();
        Player unzoned = player(map, 1, Side.T, 10);
        Player zoned = player(map, 2, Side.T, 0);

        assertNull(Perception.zoneOf(map, unzoned));
        assertEquals(LEFT, Perception.zoneOf(map, zoned));
    }
    @Test
    void deadPlayersDoNotReceivePerceptionOrEmitSoundsAndCallouts() {
        var map = twoZoneMap();
        var source = player(map, 1, Side.T, 2);
        var dead = player(map, 2, Side.CT, 3);
        var living = player(map, 3, Side.CT, 4);
        var players = List.of(source, dead, living);
        var round = new io.github.unofficialret3.cssim.engine.core.RoundState(
                new io.github.unofficialret3.cssim.engine.core.RoundRules(30, 32, 100, 400, List.of()),
                map, players, source.id());
        round.reportDeath(dead.id());
        var beliefs = beliefsFor(source, dead, living);
        Perception.recordSight(beliefs, dead, source, map, 1);
        Perception.recordSound(beliefs, source, List.of(dead, living), map, 10, .5, 1);
        Perception.recordDeath(beliefs, source, List.of(dead, living), map, 1);
        assertTrue(beliefs.get(dead.id()).beliefAbout(source.id()).isEmpty());
        assertTrue(beliefs.get(living.id()).beliefAbout(source.id()).isPresent());
        Perception.recordSound(beliefs, dead, List.of(source), map, 10, .5, 2);
        assertTrue(beliefs.get(source.id()).beliefAbout(dead.id()).isEmpty());
        var queue = new java.util.ArrayList<PendingComm>();
        var rng = new io.github.unofficialret3.cssim.engine.core.Rng(1);
        Comms.relay(queue, dead, List.of(living), source.id(), LEFT, 1, rng, 2);
        Comms.relay(queue, living, List.of(dead), source.id(), LEFT, 1, rng, 2);
        assertTrue(queue.isEmpty());
        assertEquals(new io.github.unofficialret3.cssim.engine.core.Rng(1).nextDouble(), rng.nextDouble());
    }

}
