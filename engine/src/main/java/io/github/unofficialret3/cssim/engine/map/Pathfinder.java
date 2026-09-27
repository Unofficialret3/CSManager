package io.github.unofficialret3.cssim.engine.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * A* pathfinding over a {@link GridMap} (roadmap B3), 8-directional with corner-cutting
 * prevention — a diagonal move is only allowed if both orthogonal cells next to it are
 * also walkable, so a path can never cut through the corner of two walls. Stateless:
 * operates on whichever map is passed in, doesn't cache anything.
 *
 * Determinism (roadmap 1.1): no {@code Hash*} collections anywhere — g-scores, the
 * closed set, and the came-from links are plain arrays indexed by grid coordinates (a
 * small, exactly known bounded domain), neighbor expansion always walks
 * {@link #DIRECTIONS} in the same fixed order, and the priority queue's tie-break is an
 * explicit (f-score, y, x) comparison rather than left to incidental insertion order —
 * so the same map and the same (start, goal) always produce the exact same path, on
 * every platform.
 */
public final class Pathfinder {

    private static final double ORTHOGONAL_COST = 1.0;
    private static final double DIAGONAL_COST = Math.sqrt(2.0);

    // N, NE, E, SE, S, SW, W, NW - fixed order, walked identically on every call.
    private static final int[][] DIRECTIONS = {
            {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}
    };

    private static final Comparator<Node> NODE_ORDER = Comparator.comparingDouble(Node::fScore)
            .thenComparingInt(Node::y)
            .thenComparingInt(Node::x);

    private Pathfinder() {
    }

    /**
     * One walkable step from a cell (roadmap gate 2, §2.1) — {@link #walkableNeighbors}'s
     * result element, shared by {@link #findPath} internally and by {@code
     * engine.map.analysis}'s travel-time computation.
     *
     * @param position the neighboring cell
     * @param stepCost the cost of moving there — {@link #DIAGONAL_COST} or {@link
     *                 #ORTHOGONAL_COST}, with no hazard extra cost applied
     */
    public record Neighbor(GridPosition position, double stepCost) {
    }

    /**
     * Returns every walkable cell directly reachable from {@code from} in one step, in
     * {@link #DIRECTIONS}' fixed order, applying the same corner-cutting prevention
     * {@link #findPath} uses.
     *
     * @param map  the map to query
     * @param from the cell to expand from
     * @return this cell's walkable neighbors, in fixed direction order
     * @throws IndexOutOfBoundsException if {@code from} is outside the map's bounds
     */
    public static List<Neighbor> walkableNeighbors(GridMap map, GridPosition from) {
        if (from.x() < 0 || from.x() >= map.width() || from.y() < 0 || from.y() >= map.height()) {
            throw new IndexOutOfBoundsException("from position (" + from.x() + ", " + from.y() + ") is outside map bounds [0, " + map.width() + ") x [0, " + map.height() + ")");
        }
        List<Neighbor> result = new ArrayList<>();
        for (int[] direction : DIRECTIONS) {
            int nx = from.x() + direction[0];
            int ny = from.y() + direction[1];
            if (nx < 0 || nx >= map.width() || ny < 0 || ny >= map.height()) {
                continue;
            }
            if (!map.cellAt(nx, ny).walkable()) {
                continue;
            }
            boolean diagonal = direction[0] != 0 && direction[1] != 0;
            if (diagonal && !canCutCorner(map, from.x(), from.y(), direction)) {
                continue;
            }
            result.add(new Neighbor(new GridPosition(nx, ny), diagonal ? DIAGONAL_COST : ORTHOGONAL_COST));
        }
        return result;
    }

    /**
     * Finds the shortest walkable path between two cells, if one exists.
     *
     * @param map   the map to search
     * @param start the starting cell
     * @param goal  the destination cell
     * @return the path from {@code start} to {@code goal} inclusive, in order, or
     *         {@link Optional#empty()} if {@code start} or {@code goal} isn't walkable,
     *         or no walkable path connects them
     * @throws IndexOutOfBoundsException if {@code start} or {@code goal} is outside the
     *                                    map's bounds
     */
    public static Optional<List<GridPosition>> findPath(GridMap map, GridPosition start, GridPosition goal) {
        return findPath(map, start, goal, List.of());
    }

    /**
     * Finds the shortest path between two cells, same as {@link #findPath(GridMap,
     * GridPosition, GridPosition)}, but treating every {@code hazards} entry's {@link
     * PathHazard#extraCost} as additional cost on top of the normal move cost (roadmap
     * H3) — a route can still cross a hazard if there's no cheaper way around, it just
     * won't be preferred. An empty {@code hazards} list behaves identically to the
     * plain overload.
     *
     * @param map     the map to search
     * @param start   the starting cell
     * @param goal    the destination cell
     * @param hazards extra-cost sources to route around where possible
     * @return the path from {@code start} to {@code goal} inclusive, in order, or
     *         {@link Optional#empty()} if {@code start} or {@code goal} isn't walkable,
     *         or no walkable path connects them
     * @throws IndexOutOfBoundsException if {@code start} or {@code goal} is outside the
     *                                    map's bounds
     * @throws IllegalArgumentException  if a hazard returns a negative or NaN extra cost
     *                                    for a cell the search expands ({@code +Infinity}
     *                                    is allowed and makes that cell impassable)
     */
    public static Optional<List<GridPosition>> findPath(
            GridMap map, GridPosition start, GridPosition goal, List<PathHazard> hazards) {
        if (!map.cellAt(start.x(), start.y()).walkable() || !map.cellAt(goal.x(), goal.y()).walkable()) {
            return Optional.empty();
        }
        if (start.equals(goal)) {
            return Optional.of(List.of(start));
        }

        int width = map.width();
        int height = map.height();

        double[][] gScore = new double[height][width];
        for (double[] row : gScore) {
            Arrays.fill(row, Double.POSITIVE_INFINITY);
        }
        boolean[][] closed = new boolean[height][width];
        int[][] cameFromX = new int[height][width];
        int[][] cameFromY = new int[height][width];
        for (int[] row : cameFromX) {
            Arrays.fill(row, -1);
        }
        for (int[] row : cameFromY) {
            Arrays.fill(row, -1);
        }

        gScore[start.y()][start.x()] = 0.0;

        PriorityQueue<Node> open = new PriorityQueue<>(NODE_ORDER);
        open.add(new Node(start.x(), start.y(), octileHeuristic(start, goal)));

        while (!open.isEmpty()) {
            Node current = open.poll();
            if (closed[current.y()][current.x()]) {
                continue; // stale entry - a better path to this cell was already processed
            }
            if (current.x() == goal.x() && current.y() == goal.y()) {
                return Optional.of(reconstructPath(cameFromX, cameFromY, start, goal));
            }
            closed[current.y()][current.x()] = true;

            for (int[] direction : DIRECTIONS) {
                int nx = current.x() + direction[0];
                int ny = current.y() + direction[1];
                if (nx < 0 || nx >= width || ny < 0 || ny >= height) {
                    continue;
                }
                if (closed[ny][nx] || !map.cellAt(nx, ny).walkable()) {
                    continue;
                }
                boolean diagonal = direction[0] != 0 && direction[1] != 0;
                if (diagonal && !canCutCorner(map, current.x(), current.y(), direction)) {
                    continue;
                }

                double stepCost = (diagonal ? DIAGONAL_COST : ORTHOGONAL_COST) + extraCostAt(nx, ny, hazards);
                double tentativeG = gScore[current.y()][current.x()] + stepCost;
                if (tentativeG < gScore[ny][nx]) {
                    gScore[ny][nx] = tentativeG;
                    cameFromX[ny][nx] = current.x();
                    cameFromY[ny][nx] = current.y();
                    double f = tentativeG + octileHeuristic(new GridPosition(nx, ny), goal);
                    open.add(new Node(nx, ny, f));
                }
            }
        }

        return Optional.empty();
    }

    /** Sums every hazard's extra cost at one cell - additive, since multiple fires
     * overlapping a cell should be worse to cross than either alone. Rejects a negative
     * or NaN term (roadmap §2.1-D): the octile heuristic is only admissible, and this
     * search only optimal, while every step costs at least its base move cost. {@code
     * +Infinity} stays legal — it marks a cell impassable (callers such as batch map
     * readiness probes rely on that) and never lets the heuristic overestimate. */
    private static double extraCostAt(int x, int y, List<PathHazard> hazards) {
        if (hazards.isEmpty()) {
            return 0.0;
        }
        GridPosition cell = new GridPosition(x, y);
        double extra = 0.0;
        for (PathHazard hazard : hazards) {
            double term = hazard.extraCost(cell);
            if (!(term >= 0.0)) {
                throw new IllegalArgumentException("PathHazard extra cost must be nonnegative and not NaN, was "
                        + term + " at " + cell);
            }
            extra += term;
        }
        return extra;
    }

    private static boolean canCutCorner(GridMap map, int x, int y, int[] direction) {
        boolean horizontalOpen = map.cellAt(x + direction[0], y).walkable();
        boolean verticalOpen = map.cellAt(x, y + direction[1]).walkable();
        return horizontalOpen && verticalOpen;
    }

    private static double octileHeuristic(GridPosition a, GridPosition b) {
        int dx = Math.abs(a.x() - b.x());
        int dy = Math.abs(a.y() - b.y());
        return ORTHOGONAL_COST * Math.max(dx, dy) + (DIAGONAL_COST - ORTHOGONAL_COST) * Math.min(dx, dy);
    }

    private static List<GridPosition> reconstructPath(
            int[][] cameFromX, int[][] cameFromY, GridPosition start, GridPosition goal) {
        List<GridPosition> path = new ArrayList<>();
        int x = goal.x();
        int y = goal.y();
        while (!(x == start.x() && y == start.y())) {
            path.add(new GridPosition(x, y));
            int px = cameFromX[y][x];
            int py = cameFromY[y][x];
            x = px;
            y = py;
        }
        path.add(start);
        Collections.reverse(path);
        return path;
    }

    // Open-set entry. A cell can appear multiple times with different fScores (lazy
    // deletion instead of a decrease-key); the `closed` check on poll() skips stale ones.
    private record Node(int x, int y, double fScore) {
    }
}
