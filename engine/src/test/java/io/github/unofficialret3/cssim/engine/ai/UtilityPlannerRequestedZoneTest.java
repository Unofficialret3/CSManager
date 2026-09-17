package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UtilityPlannerRequestedZoneTest {

    /** A 3-wide single-row map whose only zone is ONLY_ZONE, small enough that
     * plan()'s radial candidate stencil (radius 2/5/10/20) falls entirely out of
     * bounds from the center cell - leaving exactly one candidate, the origin itself,
     * so this test can reason exactly about which target wins and its raw value.
     *
     * <p>Note: the {@code zoneLegend} key space is independent of the {@code legend}
     * (cell) key space - here the cell legend uses {@code "."} for the single walkable
     * tile type, while the zone legend uses {@code "Z"} for the one zone, matching the
     * {@code zones} row's {@code "ZZZ"} characters (see {@code GridMapLoaderTest}'s
     * {@code TINY_MAP} for the same two-legend pattern). */
    private static GridMap tinyMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 3,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["..."],
                  "zoneLegend": { "Z": "ONLY_ZONE" },
                  "zones": ["ZZZ"]
                }
                """;
        return GridMapLoader.load(json);
    }

    @Test
    void theRequestedZoneBonusIsExactlyMultiplicativeNotAdditive() {
        GridMap map = tinyMap();
        GridPosition origin = new GridPosition(1, 0);
        List<UtilityPlanner.Threat> threats = List.of(new UtilityPlanner.Threat(origin, 1.0));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan withoutRequest = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.empty());
        UtilityPlanner.Plan requestingOwnZone = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("ONLY_ZONE")));

        assertEquals(origin, withoutRequest.target());
        assertEquals(origin, requestingOwnZone.target());
        assertTrue(withoutRequest.value() > 0, "fixture must produce a real, positive baseline opportunity");
        assertEquals(withoutRequest.value() * 1.5, requestingOwnZone.value(), 1e-9,
                "the bonus must be a 1.5x multiplier (matching UtilityPlanner.REQUESTED_ZONE_BONUS_MULTIPLIER); "
                        + "an additive +1.5 would fail this exact-ratio check instead");
    }

    @Test
    void theRequestedZoneBonusCannotManufactureValueFromZeroOpportunity() {
        GridMap map = tinyMap();
        GridPosition origin = new GridPosition(1, 0);
        // Zero mass, not an empty list - stays past plan()'s threats.isEmpty() guard,
        // so this genuinely reaches the candidate search loop and the new multiplier
        // code, unlike the original test this replaces.
        List<UtilityPlanner.Threat> zeroMassThreat = List.of(new UtilityPlanner.Threat(origin, 0.0));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan withoutRequest = UtilityPlanner.plan(map, origin, zeroMassThreat, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.empty());
        UtilityPlanner.Plan requestingOwnZone = UtilityPlanner.plan(map, origin, zeroMassThreat, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("ONLY_ZONE")));

        assertEquals(0.0, withoutRequest.value());
        assertEquals(0.0, requestingOwnZone.value(),
                "a zero-mass (zero real opportunity) threat must stay zero-value even when its own zone is requested");
    }

    /** A 5-wide single-row map with two separate zones on either side of center,
     * each holding one candidate threat cell - large enough that plan()'s stencil
     * reaches both, small enough to reason about exactly. */
    private static GridMap twoZoneMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 5,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["....."],
                  "zoneLegend": { "L": "ZONE_LEFT", "C": "ORIGIN_ZONE", "R": "ZONE_RIGHT" },
                  "zones": ["LLCRR"]
                }
                """;
        return GridMapLoader.load(json);
    }

    @Test
    void aRequestedZoneCanFlipWhichOfTwoEquallyRealThreatsGetsThrownAt() {
        GridMap map = twoZoneMap();
        GridPosition origin = new GridPosition(2, 0);
        GridPosition inLeft = new GridPosition(0, 0);
        GridPosition inRight = new GridPosition(4, 0);
        List<UtilityPlanner.Threat> threats = List.of(
                new UtilityPlanner.Threat(inLeft, 1.0), new UtilityPlanner.Threat(inRight, 1.0));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan requestingLeft = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("ZONE_LEFT")));
        UtilityPlanner.Plan requestingRight = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("ZONE_RIGHT")));

        assertEquals(inLeft, requestingLeft.target(), "requesting ZONE_LEFT must tip an equal tie toward it");
        assertEquals(inRight, requestingRight.target(), "requesting ZONE_RIGHT must tip an equal tie toward it");
    }
}
