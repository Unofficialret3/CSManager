package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialDiscovery;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialObjectives;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-C controlled fixtures for the deterministic destination scorer: joint
 * directional cover / useful angle / support / escape / travel behavior, soft
 * reservations, component-aware reachability and the declared bounds.
 */
class SpatialEvaluatorTest {
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");

    /** A 5x5 site room (x5-9, y3-7) with its direct threat entrance on the west (door
     *  (4,5) straight from T spawn) and a long secondary entrance in the north-east
     *  ((10,3), reached only via the top corridor); CT spawn is the single cell (9,7) at
     *  the site's south-east corner, so a CT start is one step from the zone edge. */
    static GridMap twoDoorMap() {
        return GridMapLoader.load("""
            {"mapId":"two_door","cellSize":32,"width":12,"height":9,
            "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
            "cells":["############",
                     "#..........#",
                     "#...######.#",
                     "#...#......#",
                     "#...#.....##",
                     "#.........##",
                     "#...#.....##",
                     "#...#.....##",
                     "############"],
            "zoneLegend":{"T":"T_SPAWN","A":"A_SITE","C":"CT_SPAWN","#":null,".":null},
            "zones":["############",
                     "#TTT.......#",
                     "#TTT######.#",
                     "#TTT#AAAAA.#",
                     "#TTT#AAAAA##",
                     "#TTT.AAAAA##",
                     "#TTT#AAAAA##",
                     "#TTT#AAAAC##",
                     "############"]}
            """);
    }

    private record Setup(GridMap map, SpatialAtlas atlas, SpatialObjectives objectives, SpatialEvaluator evaluator) {
        int id(int x, int y) {
            return atlas.cellId(new GridPosition(x, y));
        }
    }

    private static Setup setup(GridMap map) {
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);
        return new Setup(map, atlas, objectives, new SpatialEvaluator(map, atlas, objectives));
    }

    private static SpatialEvaluator.Request hold(Setup s, int observerId, List<Integer> teammates, SpatialProfile profile) {
        return new SpatialEvaluator.Request(observerId, A_SITE, profile,
                new SpatialEvaluator.ThreatRef(T_SPAWN, -1, "static:enemy-spawn"), -1, teammates, -1, List.of(), 0);
    }

    private static SpatialEvaluator.Scored scoredAt(List<SpatialEvaluator.Scored> scored, int id) {
        return scored.stream().filter(c -> c.cellId() == id).findFirst().orElseThrow();
    }

    /** Hold: the winner watches the real (shortest) threat approach from cover instead of
     *  stopping at the nearest zone edge or standing in the exposed east column that
     *  sees many threatward sectors at once. Cover, angle, escape and travel are all
     *  visible in the winning terms. */
    @Test
    void holdPrefersACoveredCellWatchingTheThreatApproachOverTheNearestEdgeAndExposedCells() {
        Setup s = setup(twoDoorMap());
        int observer = s.id(9, 7); // CT spawn, east of the site
        List<SpatialEvaluator.Scored> scored = s.evaluator().exhaustive(hold(s, observer, List.of(), SpatialProfile.HOLD));
        SpatialEvaluator.Scored best = scored.get(0);
        GridPosition bestCell = s.atlas().cell(best.cellId());

        GridPosition nearestEdge = new GridPosition(9, 6); // what nearestCellInZone picked
        assertNotEquals(nearestEdge, bestCell, "must not stop at the nearest zone edge");
        assertTrue(LineOfSight.isVisible(bestCell, new GridPosition(4, 5), List.of(new StaticSightBlocker(s.map()))),
                "the chosen hold must see the threat entrance door");
        assertTrue(best.terms().get(SpatialEvaluator.COVER) >= 0.9, () -> "covered: " + best.terms());
        assertTrue(best.terms().get(SpatialEvaluator.ANGLES) > 0, () -> "has a threatward angle: " + best.terms());
        assertEquals(1.0, best.terms().get(SpatialEvaluator.ESCAPE), 1e-9, "has escape branches and a retreat line");
        SpatialEvaluator.Scored exposed = scoredAt(scored, s.id(9, 5));
        assertTrue(exposed.terms().get(SpatialEvaluator.COVER) < best.terms().get(SpatialEvaluator.COVER),
                "the east column sees several threatward sectors");
        assertTrue(best.total() > scoredAt(scored, s.id(nearestEdge.x(), nearestEdge.y())).total());
        for (SpatialEvaluator.Scored candidate : scored) {
            assertTrue(candidate.total() >= 0 && candidate.total() <= 1, "declared normalized span");
        }
    }

    /** Support and spacing: with a teammate holding the best cell, a second player takes
     *  a different cell that still has line of sight to the teammate for a trade, rather
     *  than stacking on it. Soft only: the teammate's cell is still scored, just lower. */
    @Test
    void aTeammateAnchorProducesATradeableNonStackedSecondPosition() {
        Setup s = setup(twoDoorMap());
        int observer = s.id(9, 7);
        int firstBest = s.evaluator().exhaustive(hold(s, observer, List.of(), SpatialProfile.HOLD)).get(0).cellId();
        List<SpatialEvaluator.Scored> scored = s.evaluator().exhaustive(hold(s, observer, List.of(firstBest), SpatialProfile.HOLD));
        SpatialEvaluator.Scored second = scored.get(0);
        assertNotEquals(firstBest, second.cellId(), "soft spacing must move the second player off the teammate's cell");
        assertEquals(0.5, second.terms().get(SpatialEvaluator.SUPPORT), 1e-9, "one teammate in trade range with LOS");
        assertTrue(scored.stream().anyMatch(c -> c.cellId() == firstBest), "reservation is soft: the cell stays legal");
        assertEquals(0.0, scoredAt(scored, firstBest).terms().get(SpatialEvaluator.SPACING), 1e-9);
    }

    /** Travel and escape jointly: a fallback from the far west door region prefers a
     *  nearer covered cell with a retreat line over the best static hold on the far side. */
    @Test
    void fallbackWeighsTravelAndEscapeOverTheBestStaticHold() {
        Setup s = setup(twoDoorMap());
        int observer = s.id(5, 3); // north-west corner of the site
        SpatialEvaluator.Scored fallback = s.evaluator().exhaustive(hold(s, observer, List.of(), SpatialProfile.FALLBACK)).get(0);
        SpatialEvaluator.Scored holdFromFar = s.evaluator().exhaustive(hold(s, s.id(9, 7), List.of(), SpatialProfile.HOLD)).get(0);
        assertTrue(SpatialEvaluator.octile(s.atlas().cell(observer), s.atlas().cell(fallback.cellId()))
                <= SpatialEvaluator.octile(s.atlas().cell(observer), s.atlas().cell(holdFromFar.cellId())));
        assertTrue(fallback.terms().get(SpatialEvaluator.TRAVEL) >= 0.9, () -> "near: " + fallback.terms());
        assertTrue(fallback.terms().get(SpatialEvaluator.ESCAPE) >= 0.6, () -> "escape line: " + fallback.terms());
    }

    /** Soft reservation plus component awareness: every reachable site cell occupied by
     *  teammates still yields a reachable destination, and a disconnected free island
     *  of the same zone is never offered (no A* per rejected cell is needed for this). */
    @Test
    void fullyReservedZoneStaysReachableAndDisconnectedIslandsAreNeverCandidates() {
        GridMap map = GridMapLoader.load("""
                {"mapId":"split_zone","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["......#.....#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"OFF_MAP"},
                "zones":["TTTAAA#AMBBB#O"]}
                """);
        Setup s = setup(map);
        int observer = s.id(0, 0);
        List<Integer> occupiedByTeammates = List.of(s.id(3, 0), s.id(4, 0), s.id(5, 0));
        var request = new SpatialEvaluator.Request(observer, A_SITE, SpatialProfile.PUSH, SpatialEvaluator.ThreatRef.none(),
                -1, occupiedByTeammates, -1, List.of(), 0);
        var shortlist = s.evaluator().shortlist(request);
        assertFalse(shortlist.scored().isEmpty(), "a fully reserved zone must stay reachable");
        int island = s.id(7, 0);
        for (var candidate : shortlist.scored()) {
            assertNotEquals(island, candidate.cellId(), "the disconnected island is not a legal destination");
            assertTrue(s.atlas().reachable(observer, candidate.cellId()));
        }
        assertEquals(s.evaluator().exhaustive(request).get(0).cellId(), shortlist.scored().get(0).cellId());
    }

    /** Bounded work: a zone far larger than the candidate cap still returns at most 32
     *  candidates from at most 128 inspected entries, and preserves the commitment and
     *  critical targets first. */
    @Test
    void discoveryStaysWithinTheDeclaredBoundsAndRetainsCommitmentAndCriticalTargets() {
        StringBuilder cells = new StringBuilder();
        StringBuilder zones = new StringBuilder();
        for (int y = 0; y < 20; y++) {
            cells.append(y == 0 ? "" : ",").append('"').append(".".repeat(30)).append('"');
            zones.append(y == 0 ? "" : ",").append('"').append("TT").append("A".repeat(28)).append('"');
        }
        GridMap map = GridMapLoader.load("""
                {"mapId":"big_zone","cellSize":32,"width":30,"height":20,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":[%s],"zoneLegend":{"T":"T_SPAWN","A":"A_SITE"},"zones":[%s]}
                """.formatted(cells, zones));
        Setup s = setup(map);
        int commitment = s.id(29, 19);
        List<Integer> critical = List.of(s.id(28, 0), s.id(15, 10));
        var request = new SpatialEvaluator.Request(s.id(0, 0), A_SITE, SpatialProfile.HOLD,
                new SpatialEvaluator.ThreatRef(T_SPAWN, -1, "t"), -1, List.of(), commitment, critical, 0);
        var shortlist = s.evaluator().shortlist(request);
        assertTrue(shortlist.scored().size() <= SpatialDiscovery.MAX_CANDIDATES);
        assertEquals(SpatialDiscovery.MAX_CANDIDATES, shortlist.scored().size(), "a large zone fills the shortlist");
        assertTrue(shortlist.discovery().inspectedEntries() <= SpatialDiscovery.MAX_INSPECTED);
        List<Integer> ids = new ArrayList<>(shortlist.discovery().candidateIds());
        assertEquals(commitment, ids.get(0));
        assertTrue(ids.containsAll(critical));
    }

    /** Scoring is a pure function of its inputs: identical requests give identical
     *  candidates, totals and order (stable ties by cell ID), independent of call count. */
    @Test
    void scoringIsDeterministicAndStablyOrdered() {
        Setup s = setup(twoDoorMap());
        var request = hold(s, s.id(9, 7), List.of(s.id(7, 5)), SpatialProfile.HOLD);
        var first = s.evaluator().shortlist(request);
        var again = setup(twoDoorMap()).evaluator().shortlist(request);
        assertEquals(first.scored(), again.scored());
        for (int i = 1; i < first.scored().size(); i++) {
            var previous = first.scored().get(i - 1);
            var current = first.scored().get(i);
            assertTrue(previous.total() > current.total()
                    || (previous.total() == current.total() && previous.cellId() < current.cellId()));
        }
    }

    @Test
    void routeBudgetRefusesTheFifthQuery() {
        GridMap map = twoDoorMap();
        RouteBudget budget = new RouteBudget();
        GridPosition from = new GridPosition(1, 1);
        GridPosition to = new GridPosition(9, 7);
        for (int i = 0; i < RouteBudget.MAX_ROUTE_QUERIES; i++) {
            assertTrue(budget.findPath(map, from, to).isPresent());
        }
        assertEquals(RouteBudget.MAX_ROUTE_QUERIES - RouteBudget.FALLBACK_RESERVE, 3);
        assertTrue(budget.findPath(map, from, to).isEmpty(), "the fifth query exceeds the aggregate budget");
        assertEquals(4, budget.used());
        assertEquals(1, budget.refused());
        assertEquals(0, budget.remainingForSelection());
    }
}
