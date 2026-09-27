package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpatialDiscoveryTest {

    private static final ZoneId SPAWN = new ZoneId("SPAWN");
    private static final ZoneId SITE = new ZoneId("SITE"); // a 5-wide site

    /** 1x12 corridor: SPAWN at x=0, a 5-wide SITE at x=6..10. */
    private static GridMap corridorMap() {
        Cell[][] cells = new Cell[1][12];
        for (int x = 0; x < 12; x++) {
            ZoneId zone = x == 0 ? SPAWN : (x >= 6 && x <= 10) ? SITE : null;
            cells[0][x] = new Cell(true, false, zone, false);
        }
        return GridMapLoader.loadForTesting(new MapId("discovery-test"), 32, 12, 1, cells);
    }

    private record Fixture(SpatialAtlas atlas, SpatialObjectives objectives) {
    }

    private static Fixture fixture() {
        GridMap map = corridorMap();
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        return new Fixture(atlas, SpatialObjectives.compute(map, atlas));
    }

    @Test
    void discoveryReturnsReachableSiteMembersOrderedByDistance() {
        Fixture f = fixture();
        int observerId = f.atlas.cellId(new GridPosition(0, 0));
        var query = new DiscoveryQuery(observerId, SITE, -1, List.of(), List.of(), 32);
        DiscoveryResult result = SpatialDiscovery.discover(f.atlas, f.objectives, query);

        assertFalse(result.candidateIds().isEmpty());
        for (int id : result.candidateIds()) {
            assertTrue(f.objectives.contains(SITE, id));
        }
        assertEquals("", result.fallbackReason());
    }

    @Test
    void preservesCommitmentAndCriticalIdsFirst() {
        Fixture f = fixture();
        int observerId = f.atlas.cellId(new GridPosition(0, 0));
        int commitment = f.atlas.cellId(new GridPosition(8, 0));
        int critical = f.atlas.cellId(new GridPosition(6, 0)); // exact interaction cell
        var query = new DiscoveryQuery(observerId, SITE, commitment, List.of(critical), List.of(), 32);
        DiscoveryResult result = SpatialDiscovery.discover(f.atlas, f.objectives, query);

        assertEquals(commitment, result.candidateIds().get(0));
        assertEquals(critical, result.candidateIds().get(1));
    }

    @Test
    void rejectsQueryRequestingMoreMandatoryIdsThanCapacity() {
        Fixture f = fixture();
        int observerId = f.atlas.cellId(new GridPosition(0, 0));
        List<Integer> criticalIds = List.of(
                f.atlas.cellId(new GridPosition(6, 0)),
                f.atlas.cellId(new GridPosition(7, 0)),
                f.atlas.cellId(new GridPosition(8, 0)));
        int commitment = f.atlas.cellId(new GridPosition(9, 0));
        var query = new DiscoveryQuery(observerId, SITE, commitment, criticalIds, List.of(), 3); // 4 mandatory, capacity 3
        assertThrows(IllegalArgumentException.class, () -> SpatialDiscovery.discover(f.atlas, f.objectives, query));
    }

    @Test
    void inspectsAtMost128EntriesAndReturnsAtMost32Candidates() {
        Fixture f = fixture();
        int observerId = f.atlas.cellId(new GridPosition(0, 0));
        var query = new DiscoveryQuery(observerId, SITE, -1, List.of(), List.of(), 32);
        DiscoveryResult result = SpatialDiscovery.discover(f.atlas, f.objectives, query);
        assertTrue(result.inspectedEntries() <= SpatialDiscovery.MAX_INSPECTED);
        assertTrue(result.candidateIds().size() <= SpatialDiscovery.MAX_CANDIDATES);
    }

    @Test
    void unreachableObjectiveYieldsExplicitFallbackReason() {
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(false, true, null, false);
        cells[0][0] = new Cell(true, false, SPAWN, false);
        cells[0][4] = new Cell(true, false, SITE, false); // disconnected by a wall at x=2
        GridMap map = GridMapLoader.loadForTesting(new MapId("unreachable"), 32, 5, 1, cells);
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);

        int observerId = atlas.cellId(new GridPosition(0, 0));
        var query = new DiscoveryQuery(observerId, SITE, -1, List.of(), List.of(), 32);
        DiscoveryResult result = SpatialDiscovery.discover(atlas, objectives, query);

        assertTrue(result.candidateIds().isEmpty());
        assertEquals(-1, result.fallbackId());
        assertEquals("objective-unreachable", result.fallbackReason());
    }

    /**
     * Reproduces the "shortlist-empty" fallback branch: {@code inspected} is shared
     * across the support-anchor loop and the zone-member loop, so feeding {@link
     * DiscoveryQuery#supportAnchors()} with {@link SpatialDiscovery#MAX_INSPECTED}
     * entries belonging to a different (illegal) connectivity component exhausts the
     * inspection budget before the zone-member loop runs a single iteration, leaving
     * {@code candidates} empty while {@link SpatialObjectives#firstReachable} (which
     * doesn't consume the inspected budget) still finds a real fallback.
     */
    @Test
    void exhaustingInspectedBudgetOnIllegalSupportAnchorsYieldsShortlistEmptyFallback() {
        // 1x12 corridor (row 0) identical to fixture(), plus a walled-off row 1 (all
        // non-walkable) and a single isolated walkable cell in row 2 - its own
        // connectivity component, disconnected from the corridor both orthogonally and
        // diagonally by row 1's walls.
        Cell[][] cells = new Cell[3][12];
        for (int x = 0; x < 12; x++) {
            ZoneId zone = x == 0 ? SPAWN : (x >= 6 && x <= 10) ? SITE : null;
            cells[0][x] = new Cell(true, false, zone, false);
            cells[1][x] = new Cell(false, true, null, false);
            cells[2][x] = new Cell(false, true, null, false);
        }
        cells[2][0] = new Cell(true, false, null, false); // isolated, own component
        GridMap map = GridMapLoader.loadForTesting(new MapId("discovery-shortlist-empty"), 32, 12, 3, cells);
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);

        int observerId = atlas.cellId(new GridPosition(0, 0));
        int illegalAnchorId = atlas.cellId(new GridPosition(0, 2));
        assertNotEquals(atlas.component(observerId), atlas.component(illegalAnchorId),
                "the anchor cell must belong to a different connectivity component than the observer");

        List<Integer> illegalAnchors = java.util.Collections.nCopies(SpatialDiscovery.MAX_INSPECTED, illegalAnchorId);
        var query = new DiscoveryQuery(observerId, SITE, -1, List.of(), illegalAnchors, 32);
        DiscoveryResult result = SpatialDiscovery.discover(atlas, objectives, query);

        assertEquals(SpatialDiscovery.MAX_INSPECTED, result.inspectedEntries());
        assertEquals("shortlist-empty", result.fallbackReason());
        int expectedFallback = objectives.firstReachable(SITE, atlas.component(observerId));
        assertTrue(expectedFallback >= 0, "the corridor's SITE must be reachable from the observer's component");
        assertEquals(expectedFallback, result.fallbackId());
        // The exhausted-budget shortlist itself found nothing legal; the only entry in
        // the final result is the component-aware fallback, not the illegal anchor.
        assertEquals(List.of(expectedFallback), result.candidateIds());
        assertTrue(objectives.contains(SITE, result.fallbackId()),
                "the fallback must be a real reachable SITE cell, not the illegal anchor");
    }

    @Test
    void exactExhaustiveScanAgreesWithDiscoveryOnFullyReachableSite() {
        Fixture f = fixture();
        int observerId = f.atlas.cellId(new GridPosition(0, 0));
        var query = new DiscoveryQuery(observerId, SITE, -1, List.of(), List.of(), 32);
        DiscoveryResult result = SpatialDiscovery.discover(f.atlas, f.objectives, query);

        // Exhaustive reference: every SITE member, since the whole corridor is one component
        // and SITE has only 5 members - well under the 32-candidate bound, so discovery must
        // find exactly all of them (zero missed legal objective-critical targets in this case).
        List<Integer> exhaustive = f.objectives.memberCellIdsSorted(SITE);
        assertEquals(exhaustive.size(), result.candidateIds().size());
        assertTrue(result.candidateIds().containsAll(exhaustive));
    }
}
