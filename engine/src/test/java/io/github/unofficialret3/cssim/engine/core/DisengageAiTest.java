package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.Perception;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Behavior tests for the F1 disengage reflex, independent of facing or combat. */
class DisengageAiTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);

    // A single row of six cells, split into three two-cell zones: A | B | C.
    private static final GridMap ROW_OF_ZONES = GridMapLoader.load("""
            {"mapId":"disengage_test","cellSize":32,"width":6,"height":1,
            "legend":{".":{"walkable":true,"blocksSight":false}},
            "cells":["......"],
            "zoneLegend":{"A":"ZONE_A","B":"ZONE_B","C":"ZONE_C"},"zones":["AABBCC"]}
            """);

    /** Test-only movement stub: actually advances the mover, does nothing else — the same
     *  role {@code PlaceholderAi} plays underneath {@code DisengageAi} in production. */
    private static final class Stepper implements RoundDriver {
        private final List<Player> players;
        Stepper(List<Player> players) { this.players = players; }
        @Override public void advanceOneTick(RoundState round) {
            for (Player p : players) if (p.alive()) p.mover().advanceOneTick();
        }
        @Override public double facingDegrees(PlayerId id) { return 0.0; }
    }

    private static Player playerAt(int id, int x) {
        return new Player(new PlayerId(id), Side.T,
                new Mover(ROW_OF_ZONES, ROW_OF_ZONES.cellCenter(new GridPosition(x, 0)), 320), STEADY);
    }

    private static ZoneId zoneOf(Player p) {
        return Perception.zoneOf(ROW_OF_ZONES, p);
    }

    private static void ticks(DisengageAi ai, int count) {
        for (int i = 0; i < count; i++) ai.advanceOneTick(null);
    }

    @Test void reroutesToThePreviousZoneExactlyOnceWhenHurtBelowThreshold() {
        Player p = playerAt(1, 0);
        DisengageAi ai = new DisengageAi(new Stepper(List.of(p)), ROW_OF_ZONES, List.of(p));

        p.mover().followPath(Pathfinder.findPath(ROW_OF_ZONES, new GridPosition(0, 0), new GridPosition(5, 0)).orElseThrow());
        ticks(ai, 20);
        assertEquals(new ZoneId("ZONE_C"), zoneOf(p), "walked A -> B -> C before getting hurt");

        p.takeDamage(65); // 35 health left, below the 40% threshold
        ticks(ai, 20);
        assertEquals(new ZoneId("ZONE_B"), zoneOf(p), "reroutes one zone back, not all the way to spawn");
        assertFalse(p.mover().isMoving(), "settles in the fallback zone rather than continuing past it");

        // One-shot: still hurt, but manually sent back into C - must not trigger a second disengage.
        p.mover().followPath(Pathfinder.findPath(ROW_OF_ZONES, ROW_OF_ZONES.gridPositionOf(p.mover().position()), new GridPosition(5, 0)).orElseThrow());
        ticks(ai, 20);
        assertEquals(new ZoneId("ZONE_C"), zoneOf(p), "the one-shot flag never re-triggers, even while still hurt");
    }

    @Test void doesNotRerouteWhenHurtBeforeAnyZoneTransition() {
        Player p = playerAt(1, 0);
        DisengageAi ai = new DisengageAi(new Stepper(List.of(p)), ROW_OF_ZONES, List.of(p));

        ticks(ai, 1); // establishes zone history at the spawn zone, with no transition yet
        p.takeDamage(65);
        ticks(ai, 20);

        assertEquals(new ZoneId("ZONE_A"), zoneOf(p), "no prior zone exists yet, so there's nowhere defensible to reroute to");
        assertFalse(p.mover().isMoving());
    }
}
