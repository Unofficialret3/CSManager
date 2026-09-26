package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.RoundRules;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommsTest {

    private static final PlayerId ENEMY = new PlayerId(99);
    private static final ZoneId MID = new ZoneId("MID");

    private static GridMap map() {
        return GridMapLoader.load("""
                {
                  "mapId": "test", "cellSize": 32, "width": 3, "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["..."],
                  "zoneLegend": { ".": null },
                  "zones": ["..."]
                }
                """);
    }

    private static Player player(GridMap map, int id, double communication) {
        return player(map, id, communication, false);
    }

    private static Player player(GridMap map, int id, double communication, boolean isDesignatedIgl) {
        Mover mover = new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0);
        Attributes attributes = new Attributes(50, 50, 50, 50, 50, 50, communication);
        return new Player(new PlayerId(id), Side.T, mover, attributes, Disposition.NEUTRAL, isDesignatedIgl);
    }

    /** Kills {@code target} outright via a throwaway {@link RoundState} — the same
     * indirection {@code PerceptionTest} uses, since {@code Player.kill()} is
     * package-private to {@code engine.core} and unreachable from this package. */
    private static void kill(GridMap map, Player bombCarrier, List<Player> players, Player target) {
        RoundRules rules = new RoundRules(30, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, bombCarrier.id());
        round.reportDeath(target.id());
    }

    @Test
    void neverDropsAtMaxCombinedCommunication() {
        GridMap map = map();
        Player sender = player(map, 1, 100);
        Player teammate = player(map, 2, 100);
        List<PendingComm> queue = new ArrayList<>();
        Rng rng = new Rng(0);

        for (int i = 0; i < 500; i++) {
            Comms.relay(queue, sender, List.of(sender, teammate), ENEMY, MID, 1.0, rng, 0);
        }

        assertEquals(500, queue.size(), "max Communication on both sides should never drop a message");
    }

    @Test
    void sometimesDropsAtZeroCombinedCommunication() {
        GridMap map = map();
        Player sender = player(map, 1, 0);
        Player teammate = player(map, 2, 0);
        List<PendingComm> queue = new ArrayList<>();
        Rng rng = new Rng(0);

        for (int i = 0; i < 500; i++) {
            Comms.relay(queue, sender, List.of(sender, teammate), ENEMY, MID, 1.0, rng, 0);
        }

        assertTrue(queue.size() < 500, "zero Communication on both sides should drop at least some messages");
        assertTrue(queue.size() > 0, "even zero Communication shouldn't drop every single message (MAX_DROP_CHANCE < 1)");
    }

    @Test
    void deliveredConfidenceIsDiscountedByBothSidesAtOnce() {
        GridMap map = map();
        Player goodSender = player(map, 1, 100);
        Player goodReceiver = player(map, 2, 100);
        Player badSender = player(map, 3, 0);
        Player badReceiver = player(map, 4, 0);
        List<PendingComm> highQuality = new ArrayList<>();
        List<PendingComm> lowQuality = new ArrayList<>();

        Comms.relay(highQuality, goodSender, List.of(goodSender, goodReceiver), ENEMY, MID, 1.0, new Rng(1), 0);
        Comms.relay(lowQuality, badSender, List.of(badSender, badReceiver), ENEMY, MID, 1.0, new Rng(1), 0);

        assertEquals(1, highQuality.size());
        assertEquals(1.0, highQuality.get(0).confidence(), 1e-9, "max Communication both sides should keep full confidence");
        if (!lowQuality.isEmpty()) {
            assertTrue(lowQuality.get(0).confidence() < highQuality.get(0).confidence(),
                    "zero Communication both sides should discount confidence below the high-quality case");
        }
    }

    @Test
    void queuesADeliveryAFewTicksInTheFuture() {
        GridMap map = map();
        Player sender = player(map, 1, 100);
        Player teammate = player(map, 2, 100);
        List<PendingComm> queue = new ArrayList<>();

        Comms.relay(queue, sender, List.of(sender, teammate), ENEMY, MID, 0.8, new Rng(0), 10);

        PendingComm queued = queue.get(0);
        assertEquals(teammate.id(), queued.recipient());
        assertEquals(ENEMY, queued.enemyId());
        assertEquals(MID, queued.zone());
        assertEquals(10 + Comms.CALLOUT_DELAY_TICKS, queued.deliveryTick());
    }

    @Test
    void neverRelaysToTheSenderThemselves() {
        GridMap map = map();
        Player sender = player(map, 1, 100);
        List<PendingComm> queue = new ArrayList<>();

        Comms.relay(queue, sender, List.of(sender), ENEMY, MID, 1.0, new Rng(0), 0);

        assertTrue(queue.isEmpty());
    }

    @Test
    void aDeadNonIglTeammateStillNeverReceivesARelay() {
        GridMap map = map();
        Player sender = player(map, 1, 100);
        Player deadTeammate = player(map, 2, 100, false);
        kill(map, sender, List.of(sender, deadTeammate), deadTeammate);
        assertFalse(deadTeammate.alive());
        List<PendingComm> queue = new ArrayList<>();

        Comms.relay(queue, sender, List.of(sender, deadTeammate), ENEMY, MID, 1.0, new Rng(0), 0);

        assertTrue(queue.isEmpty(), "a dead non-IGL teammate must never receive a relay");
    }

    @Test
    void aDeadDesignatedIglStillReceivesARelay() {
        GridMap map = map();
        Player sender = player(map, 1, 100);
        Player deadIgl = player(map, 2, 100, true);
        Player livingControl = player(map, 3, 100, false);
        kill(map, sender, List.of(sender, deadIgl), deadIgl);
        assertFalse(deadIgl.alive());
        assertTrue(deadIgl.isDesignatedIgl());

        List<PendingComm> queueForDeadIgl = new ArrayList<>();
        Comms.relay(queueForDeadIgl, sender, List.of(sender, deadIgl), ENEMY, MID, 1.0, new Rng(7), 0);

        List<PendingComm> queueForLivingControl = new ArrayList<>();
        Comms.relay(queueForLivingControl, sender, List.of(sender, livingControl), ENEMY, MID, 1.0, new Rng(7), 0);

        assertEquals(1, queueForLivingControl.size());
        assertEquals(1, queueForDeadIgl.size(), "a dead designated IGL should still receive a relay");
        assertEquals(queueForLivingControl.get(0).confidence(), queueForDeadIgl.get(0).confidence(), 1e-9,
                "a dead designated IGL gets the same delay/confidence-discount math as a living recipient");
        assertEquals(queueForLivingControl.get(0).deliveryTick(), queueForDeadIgl.get(0).deliveryTick());
    }

    @Test
    void rejectsInvalidPendingComm() {
        assertThrows(NullPointerException.class, () -> new PendingComm(null, ENEMY, MID, 1.0, 0));
        assertThrows(NullPointerException.class, () -> new PendingComm(new PlayerId(1), null, MID, 1.0, 0));
        assertThrows(NullPointerException.class, () -> new PendingComm(new PlayerId(1), ENEMY, null, 1.0, 0));
        assertThrows(IllegalArgumentException.class, () -> new PendingComm(new PlayerId(1), ENEMY, MID, 1.0, -1));
        assertThrows(IllegalArgumentException.class, () -> new PendingComm(new PlayerId(1), ENEMY, MID, 1.5, 0));
    }
}
