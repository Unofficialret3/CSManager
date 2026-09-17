package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Internal policy tests isolate useful geometry, uncertainty and shared inventory costs. */
class UtilityPlannerTest {
    private final GridMap map = GridMapLoader.load("""
            {"mapId":"utility_test","cellSize":32,"width":14,"height":1,
             "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
             "cells":["............#."],
             "zoneLegend":{"A":"A","B":"B","#":null,"O":"O"},
             "zones":["AAAAAABBBBBB#O"]}
            """);
    private final List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
    private final List<UtilityPlanner.Threat> threat = List.of(new UtilityPlanner.Threat(cell(10), 1));

    private static GridPosition cell(int x) { return new GridPosition(x, 0); }
    private UtilityPlanner.Ally ally(double facing) {
        return new UtilityPlanner.Ally(map.cellCenter(cell(2)), facing, false);
    }

    @Test void emptyKnowledgeHasZeroResourceValueForBothKinds() {
        for (UtilityKind kind : List.of(UtilityKind.SMOKE, UtilityKind.FLASH)) {
            assertEquals(0, UtilityPlanner.plan(map, cell(2), List.of(), List.of(ally(0)), blockers,
                    List.of(), Side.T, kind, 2, 0, Optional.empty()).value());
        }
    }

    @Test void flashPenalizesFacingTeammatesAndWeakEvidence() {
        double away = UtilityPlanner.value(map, cell(5), threat, List.of(ally(180)), blockers, UtilityKind.FLASH);
        double toward = UtilityPlanner.value(map, cell(5), threat, List.of(ally(0)), blockers, UtilityKind.FLASH);
        assertTrue(away > toward && toward > 0);
        double weak = UtilityPlanner.value(map, cell(5),
                List.of(new UtilityPlanner.Threat(cell(10), 0.1)), List.of(ally(180)), blockers, UtilityKind.FLASH);
        assertTrue(weak < away);
    }

    @Test void wallsAndLiveSmokeBlockExpectedFlashEffect() {
        assertEquals(0, UtilityPlanner.value(map, cell(5),
                List.of(new UtilityPlanner.Threat(cell(13), 1)), List.of(ally(180)), blockers, UtilityKind.FLASH));
        List<SightBlocker> smoked = List.of(new StaticSightBlocker(map), new SmokeCloud(cell(8), 0, 0, 10, 1));
        assertEquals(0, UtilityPlanner.value(map, cell(5), threat, List.of(ally(180)), smoked, UtilityKind.FLASH));
    }

    @Test void smokeMustBlockAThreatLineAndAccountsForAdvancingTeammates() {
        double holding = UtilityPlanner.value(map, cell(6), threat, List.of(ally(0)), blockers, UtilityKind.SMOKE);
        double moving = UtilityPlanner.value(map, cell(6), threat,
                List.of(new UtilityPlanner.Ally(ally(0).position(), 0, true)), blockers, UtilityKind.SMOKE);
        assertTrue(holding > 0);
        assertTrue(moving <= holding);
        assertEquals(0, UtilityPlanner.value(map, cell(6),
                List.of(new UtilityPlanner.Threat(cell(13), 1)), List.of(ally(0)), blockers, UtilityKind.SMOKE));
    }

    @Test void repeatedThrowsCostInventoryAndReservationsExpire() {
        var first = UtilityPlanner.plan(map, cell(2), threat, List.of(ally(0)), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 2, 0, Optional.empty());
        var reservation = new UtilityPlanner.Reservation(Side.T, UtilityKind.FLASH, first.target(), 20);
        var repeated = UtilityPlanner.plan(map, cell(2), threat, List.of(ally(0)), blockers,
                List.of(reservation), Side.T, UtilityKind.FLASH, 2, 0, Optional.empty());
        assertTrue(repeated.value() < first.value());
        assertEquals(first, UtilityPlanner.plan(map, cell(2), threat, List.of(ally(0)), blockers,
                List.of(reservation), Side.T, UtilityKind.FLASH, 2, 20, Optional.empty()));
        assertTrue(UtilityPlanner.plan(map, cell(2), threat, List.of(ally(0)), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.empty()).value() < first.value());
        assertTrue(map.cellAt(first.target().x(), first.target().y()).walkable());
        assertNotEquals(cell(13), first.target());
    }
}
