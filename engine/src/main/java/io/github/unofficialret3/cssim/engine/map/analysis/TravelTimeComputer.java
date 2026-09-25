package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.PathHazard;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Multi-source Dijkstra from a spawn zone's walkable cells to every reachable cell
 * on a map (roadmap gate 2, §2.1), using {@link Pathfinder}'s own step costs and
 * corner-cutting rule via {@link Pathfinder#walkableNeighbors}. Deterministic: the
 * priority queue's tie-break is an explicit (distance, y, x) order, matching {@link
 * Pathfinder}'s own determinism discipline (CLAUDE.md 1.1).
 */
public final class TravelTimeComputer {

    private TravelTimeComputer() {
    }

    private record Node(int x, int y, double distance) {
    }

    private static final Comparator<Node> NODE_ORDER = Comparator.comparingDouble(Node::distance)
            .thenComparingInt(Node::y)
            .thenComparingInt(Node::x);

    /**
     * Computes travel time from every walkable cell in {@code spawnZone} to every
     * reachable cell on {@code map}.
     *
     * @param map       the map to compute over
     * @param spawnZone the source zone — every walkable cell in it starts at
     *                  distance 0
     * @return the resulting field, {@link Double#POSITIVE_INFINITY} for any cell
     *         not reachable from {@code spawnZone}
     * @throws NullPointerException     if {@code map} or {@code spawnZone} is null
     * @throws IllegalArgumentException if {@code spawnZone} has no walkable cells
     *                                  on {@code map}
     */
    public static TravelTimeField compute(GridMap map, ZoneId spawnZone) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(spawnZone, "spawnZone");
        List<GridPosition> sources = map.walkableCellsInZone(spawnZone);
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("spawnZone has no walkable cells: " + spawnZone);
        }
        return compute(map, sources, cell -> 0.0);
    }

    /**
     * Multi-source Dijkstra from {@code sources}, adding {@code hazard}'s extra cost
     * for every step onto a cell — the {@link PathHazard} avoid-but-don't-forbid
     * mechanism {@link Pathfinder#findPath(GridMap, GridPosition, GridPosition, List)}
     * uses, applied to a whole field. Package-private: only {@link
     * SiteEntryComputer}'s site-avoiding doorway backtrace needs it; every public
     * travel-time field is hazard-free.
     *
     * @param map     the map to compute over
     * @param sources the cells at distance 0 (may be empty: every cell is then
     *                unreachable)
     * @param hazard  extra cost of stepping onto a cell; must never be negative
     * @return the resulting field, {@link Double#POSITIVE_INFINITY} for any cell
     *         not reachable from {@code sources}
     */
    static TravelTimeField compute(GridMap map, List<GridPosition> sources, PathHazard hazard) {
        int width = map.width();
        int height = map.height();
        double[][] distance = new double[height][width];
        for (double[] row : distance) {
            Arrays.fill(row, Double.POSITIVE_INFINITY);
        }
        boolean[][] settled = new boolean[height][width];
        PriorityQueue<Node> open = new PriorityQueue<>(NODE_ORDER);
        for (GridPosition source : sources) {
            distance[source.y()][source.x()] = 0.0;
            open.add(new Node(source.x(), source.y(), 0.0));
        }
        while (!open.isEmpty()) {
            Node current = open.poll();
            if (settled[current.y()][current.x()]) {
                continue;
            }
            settled[current.y()][current.x()] = true;
            for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, new GridPosition(current.x(), current.y()))) {
                int nx = neighbor.position().x();
                int ny = neighbor.position().y();
                if (settled[ny][nx]) {
                    continue;
                }
                double tentative = current.distance() + neighbor.stepCost() + hazard.extraCost(neighbor.position());
                if (tentative < distance[ny][nx]) {
                    distance[ny][nx] = tentative;
                    open.add(new Node(nx, ny, tentative));
                }
            }
        }
        return new TravelTimeField(width, height, distance);
    }
}
