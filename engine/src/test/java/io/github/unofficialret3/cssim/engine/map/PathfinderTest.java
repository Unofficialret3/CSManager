package io.github.unofficialret3.cssim.engine.map;

import io.github.unofficialret3.cssim.engine.utility.MolotovFire;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathfinderTest {

    // Every consecutive pair is a valid single step (adjacent, destination walkable,
    // and - for diagonals - not cutting through two orthogonal walls); first/last match.
    private static void assertValidPath(GridMap map, GridPosition start, GridPosition goal, List<GridPosition> path) {
        assertEquals(start, path.get(0));
        assertEquals(goal, path.get(path.size() - 1));

        for (int i = 0; i < path.size() - 1; i++) {
            GridPosition from = path.get(i);
            GridPosition to = path.get(i + 1);
            int dx = to.x() - from.x();
            int dy = to.y() - from.y();

            assertTrue(Math.abs(dx) <= 1 && Math.abs(dy) <= 1 && (dx != 0 || dy != 0),
                    "step " + from + " -> " + to + " is not a valid single move");
            assertTrue(map.cellAt(to.x(), to.y()).walkable(), to + " is not walkable");

            if (dx != 0 && dy != 0) {
                boolean horizontalOpen = map.cellAt(from.x() + dx, from.y()).walkable();
                boolean verticalOpen = map.cellAt(from.x(), from.y() + dy).walkable();
                assertTrue(horizontalOpen && verticalOpen,
                        "diagonal step " + from + " -> " + to + " cuts through a wall corner");
            }
        }
    }

    @Test
    void withNoHazardsMatchesThePlainOverload() {
        GridMap map = TestMaps.openMap("...", "...", "...");

        Optional<List<GridPosition>> plain = Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2));
        Optional<List<GridPosition>> withEmptyHazards =
                Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2), List.of());

        assertEquals(plain, withEmptyHazards);
    }

    /** Roadmap §2.1-D: a negative or NaN extra cost would break the octile heuristic's
     *  admissibility (and so A*'s optimality), so it is rejected loudly instead of
     *  silently producing a wrong route. Zero is fine, and {@code +Infinity} keeps its
     *  existing meaning — an impassable cell, avoided when any detour exists. */
    @Test
    void rejectsNegativeOrNaNHazardCostsButKeepsInfinityAsImpassable() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        for (double bad : new double[]{-0.5, Double.NaN, Double.NEGATIVE_INFINITY}) {
            PathHazard hazard = cell -> cell.equals(new GridPosition(1, 0)) ? bad : 0.0;
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 0), List.of(hazard)),
                    "extra cost " + bad);
        }
        PathHazard zero = cell -> 0.0;
        assertEquals(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 0)),
                Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 0), List.of(zero)));
        PathHazard wall = cell -> cell.equals(new GridPosition(1, 0)) ? Double.POSITIVE_INFINITY : 0.0;
        List<GridPosition> around = Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 0), List.of(wall))
                .orElseThrow();
        assertFalse(around.contains(new GridPosition(1, 0)), "an infinite cost is avoided, not rejected");
    }

    @Test
    void detoursAroundAHighCostHazardCell() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        GridPosition hazardCell = new GridPosition(1, 1);
        PathHazard hazard = cell -> cell.equals(hazardCell) ? 20.0 : 0.0;

        Optional<List<GridPosition>> path =
                Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2), List.of(hazard));

        assertTrue(path.isPresent());
        assertValidPath(map, new GridPosition(0, 0), new GridPosition(2, 2), path.get());
        assertFalse(path.get().contains(hazardCell), "should detour around the high-cost cell instead of paying for it");
    }

    /** Roadmap H3's own DoD proof: a real, active {@link MolotovFire} - not a test
     * double - actually changes pathfinding's chosen route, end to end. A large enough
     * grid that a genuine hazard-free detour exists and costs less than paying the
     * hazard (unlike a tight 3x3 grid, where every corner-to-corner route is forced
     * through at least one hazardous cell and the "detour" would cost more, not less). */
    @Test
    void anActiveMolotovFireIsARealPathHazard() {
        GridMap map = TestMaps.openMap(".....", ".....", ".....", ".....", ".....");
        GridPosition center = new GridPosition(2, 2);
        MolotovFire fire = new MolotovFire(center, 0, 0, 10, 1.0); // active immediately

        Optional<List<GridPosition>> path =
                Pathfinder.findPath(map, new GridPosition(0, 2), new GridPosition(4, 2), List.of(fire));

        assertTrue(path.isPresent());
        assertValidPath(map, new GridPosition(0, 2), new GridPosition(4, 2), path.get());
        for (GridPosition step : path.get()) {
            assertFalse(fire.isBurning(step), "should detour around every burning cell, found " + step + " in the path");
        }
    }

    @Test
    void straightDiagonalPathInOpenGrid() {
        GridMap map = TestMaps.openMap("...", "...", "...");

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2));

        assertTrue(path.isPresent());
        assertEquals(List.of(new GridPosition(0, 0), new GridPosition(1, 1), new GridPosition(2, 2)), path.get());
    }

    @Test
    void startEqualsGoalReturnsSingleCellPath() {
        GridMap map = TestMaps.openMap("...", "...", "...");
        GridPosition point = new GridPosition(1, 1);

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, point, point);

        assertEquals(Optional.of(List.of(point)), path);
    }

    @Test
    void unwalkableStartReturnsEmpty() {
        GridMap map = TestMaps.openMap("#..", "...", "...");

        assertTrue(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2)).isEmpty());
    }

    @Test
    void unwalkableGoalReturnsEmpty() {
        GridMap map = TestMaps.openMap("...", "...", "..#");

        assertTrue(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2)).isEmpty());
    }

    @Test
    void noPathWhenGoalIsFullyWalledOff() {
        GridMap map = TestMaps.openMap(
                "....",
                ".##.",
                ".#.#",
                ".###"
        );
        // (2,2) is walkable but every neighbor around it is a wall or map edge.

        assertTrue(Pathfinder.findPath(map, new GridPosition(0, 0), new GridPosition(2, 2)).isEmpty());
    }

    @Test
    void cornerCuttingPreventsDiagonalThroughTwoWalls() {
        // #.
        // .#
        // Moving (1,0) -> (0,1) diagonally would cut through both wall corners; with no
        // room to detour in a 2x2 grid, that makes the goal unreachable.
        GridMap map = TestMaps.openMap("#.", ".#");

        assertTrue(Pathfinder.findPath(map, new GridPosition(1, 0), new GridPosition(0, 1)).isEmpty());
    }

    @Test
    void pathDetoursAroundCornerCutWall() {
        GridMap map = TestMaps.openMap("...", ".#.", "...");
        GridPosition start = new GridPosition(0, 0);
        GridPosition goal = new GridPosition(2, 2);

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, start, goal);

        assertTrue(path.isPresent());
        assertFalse(path.get().contains(new GridPosition(1, 1)), "path must not step on the wall");
        assertValidPath(map, start, goal, path.get());
    }

    @Test
    void arena01HasAWalkablePathFromTSpawnToASite() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        GridMap map = GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));

        GridPosition tSpawn = new GridPosition(3, 9);
        GridPosition aSite = new GridPosition(28, 3);

        Optional<List<GridPosition>> path = Pathfinder.findPath(map, tSpawn, aSite);

        assertTrue(path.isPresent());
        assertValidPath(map, tSpawn, aSite, path.get());
        // Must not cross the wall dividing RAMP from MID (roadmap B2's hand-authored map).
        assertFalse(path.get().contains(new GridPosition(15, 6)));
    }
}
