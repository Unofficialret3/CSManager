package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the map's control point — the region genuinely used by BOTH teams' routes
 * to BOTH sites (roadmap gate 2, §2.3). Geometry-driven: only {@code T_SPAWN},
 * {@code CT_SPAWN}, {@code A_SITE} and {@code B_SITE} are trusted; every other
 * authored zone name is only used to label the result.
 *
 * <p>A walkable cell outside those four zones is a candidate only if it lies on
 * <em>all four</em> canonical routes — T-to-A, T-to-B, CT-to-A and CT-to-B. "On a
 * route" is near-shortest, not exact-shortest: the cell's combined distance from
 * the route's source and to its destination must be within {@link
 * #ROUTE_SLACK_TICKS} of that route's shortest distance. The full four-way
 * conjunction is deliberate: a counted "3 of 4" scheme lets a zone qualify on both
 * of T's routes (which share a trunk before forking on nearly every map) plus a
 * single CT route, with the other CT route nowhere near it.
 *
 * <p>Candidate cells are grouped into 4-connected clusters; the largest cluster
 * (first discovered in row-major order on a size tie) is attributed to the authored
 * zone with the highest <em>qualifying fraction</em> — its cells inside the cluster
 * divided by all of its walkable cells on the map — so a small zone that is wholly
 * the hub beats a large zone whose edge merely spills into it. Ties fall back to
 * the raw cell count inside the cluster, then to lexical zone-name order. No
 * candidate cells, or a winning cluster with no authored zone in it, means
 * explicitly no control point — never a fallback guess at the largest zone.
 */
public final class ControlPointComputer {

    /** Tolerance (ticks) for accepting a cell as being on a route: a cell is on a
     *  route if its combined distance is within this many ticks of that route's
     *  shortest possible distance, allowing for branching map geometry where exact
     *  shortest paths diverge. Kept at 80 after a 40–120 sweep over Map1–Map7:
     *  below ~65 the reference map (Map1) finds nothing, at 65–75 its CT_MID
     *  resolves from only a sliver of qualifying cells, and above ~100 the
     *  qualifying region grows toward most of the map. Unsourced placeholder,
     *  tunable in gate 4 alongside the rest of this package's thresholds. */
    static final int ROUTE_SLACK_TICKS = 80;

    /** The four trusted zones — routes run between them, so they are never
     *  candidates themselves. */
    private static final Set<String> GIVEN_ZONES = Set.of("T_SPAWN", "CT_SPAWN", "A_SITE", "B_SITE");

    private static final double EPSILON = 1e-6;
    private static final int[][] DIRECTIONS_4 = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private ControlPointComputer() {
    }

    /**
     * Finds the map's control point, if it has one.
     *
     * @param map      the map to analyze
     * @param tField   travel time from {@code T_SPAWN}
     * @param ctField  travel time from {@code CT_SPAWN}
     * @param aField   travel time from {@code A_SITE}
     * @param bField   travel time from {@code B_SITE}
     * @return the control point zone, or {@link Optional#empty()} if no cell lies
     *         on all four canonical routes or if the largest cluster of such cells
     *         contains no authored (non-given) zone
     * @throws NullPointerException if any argument is null
     */
    public static Optional<ZoneId> compute(GridMap map, TravelTimeField tField, TravelTimeField ctField,
            TravelTimeField aField, TravelTimeField bField) {
        Set<GridPosition> candidateCells = candidateCells(map, tField, ctField, aField, bField);
        if (candidateCells.isEmpty()) {
            return Optional.empty();
        }

        // Cluster cells by 4-directional adjacency using BFS
        boolean[][] visited = new boolean[map.height()][map.width()];
        List<List<GridPosition>> clusters = new ArrayList<>();
        for (GridPosition seed : candidateCells) {
            if (visited[seed.y()][seed.x()]) {
                continue;
            }
            List<GridPosition> cluster = new ArrayList<>();
            ArrayDeque<GridPosition> queue = new ArrayDeque<>();
            queue.add(seed);
            visited[seed.y()][seed.x()] = true;
            while (!queue.isEmpty()) {
                GridPosition current = queue.poll();
                cluster.add(current);
                for (int[] direction : DIRECTIONS_4) {
                    GridPosition neighbor = new GridPosition(current.x() + direction[0], current.y() + direction[1]);
                    if (neighbor.x() < 0 || neighbor.x() >= map.width()
                            || neighbor.y() < 0 || neighbor.y() >= map.height()) {
                        continue;
                    }
                    if (visited[neighbor.y()][neighbor.x()] || !candidateCells.contains(neighbor)) {
                        continue;
                    }
                    visited[neighbor.y()][neighbor.x()] = true;
                    queue.add(neighbor);
                }
            }
            clusters.add(cluster);
        }

        // Find the largest cluster (first discovered wins ties)
        List<GridPosition> largestCluster = clusters.get(0);
        for (List<GridPosition> cluster : clusters) {
            if (cluster.size() > largestCluster.size()) {
                largestCluster = cluster;
            }
        }

        // Attribute the largest cluster to the zone with the highest qualifying
        // fraction (its cells in the cluster / all its walkable cells on the map)
        Map<ZoneId, Integer> zoneCounts = new LinkedHashMap<>();
        for (GridPosition cell : largestCluster) {
            var cellZone = map.cellAt(cell.x(), cell.y()).zoneId();
            if (cellZone != null && !GIVEN_ZONES.contains(cellZone.value())) {
                zoneCounts.put(cellZone, zoneCounts.getOrDefault(cellZone, 0) + 1);
            }
        }

        if (zoneCounts.isEmpty()) {
            return Optional.empty();
        }

        ZoneId bestZone = null;
        int bestInCluster = 0;
        int bestTotal = 1;
        for (Map.Entry<ZoneId, Integer> entry : zoneCounts.entrySet()) {
            ZoneId zone = entry.getKey();
            int inCluster = entry.getValue();
            int total = map.walkableCellsInZone(zone).size();
            if (bestZone == null || beats(zone, inCluster, total, bestZone, bestInCluster, bestTotal)) {
                bestZone = zone;
                bestInCluster = inCluster;
                bestTotal = total;
            }
        }
        return Optional.of(bestZone);
    }

    /**
     * Whether zone {@code a} should be attributed the cluster over zone {@code b}:
     * higher qualifying fraction first (compared exactly by cross-multiplication, no
     * floating point), then more cells in the cluster, then lexically smaller name.
     * Private: the ordering is only meaningful inside {@link #compute}'s attribution.
     */
    private static boolean beats(ZoneId a, int aInCluster, int aTotal, ZoneId b, int bInCluster, int bTotal) {
        long lhs = (long) aInCluster * bTotal;
        long rhs = (long) bInCluster * aTotal;
        if (lhs != rhs) {
            return lhs > rhs;
        }
        if (aInCluster != bInCluster) {
            return aInCluster > bInCluster;
        }
        return a.value().compareTo(b.value()) < 0;
    }

    /**
     * Collects every walkable cell outside the four given zones that lies on all
     * four canonical routes (T-to-A, T-to-B, CT-to-A, CT-to-B), each within {@link
     * #ROUTE_SLACK_TICKS} of that route's shortest distance. Package-private so
     * tests can assert which cells genuinely qualify, not just the final label.
     *
     * @param map     the map to analyze
     * @param tField  travel time from {@code T_SPAWN}
     * @param ctField travel time from {@code CT_SPAWN}
     * @param aField  travel time from {@code A_SITE}
     * @param bField  travel time from {@code B_SITE}
     * @return the qualifying cells in row-major order (y, then x)
     * @throws NullPointerException if any argument is null
     */
    static Set<GridPosition> candidateCells(GridMap map, TravelTimeField tField, TravelTimeField ctField,
            TravelTimeField aField, TravelTimeField bField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(tField, "tField");
        Objects.requireNonNull(ctField, "ctField");
        Objects.requireNonNull(aField, "aField");
        Objects.requireNonNull(bField, "bField");

        double tToA = shortestDistance(map, tField, aField);
        double tToB = shortestDistance(map, tField, bField);
        double ctToA = shortestDistance(map, ctField, aField);
        double ctToB = shortestDistance(map, ctField, bField);

        Set<GridPosition> candidateCells = new LinkedHashSet<>();
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                var cell = map.cellAt(x, y);
                if (!cell.walkable()) {
                    continue;
                }
                if (cell.zoneId() != null && GIVEN_ZONES.contains(cell.zoneId().value())) {
                    continue;
                }
                GridPosition pos = new GridPosition(x, y);
                if (isOnRoute(pos, tField, aField, tToA)
                        && isOnRoute(pos, tField, bField, tToB)
                        && isOnRoute(pos, ctField, aField, ctToA)
                        && isOnRoute(pos, ctField, bField, ctToB)) {
                    candidateCells.add(pos);
                }
            }
        }
        return candidateCells;
    }

    private static double shortestDistance(GridMap map, TravelTimeField from, TravelTimeField to) {
        double best = Double.POSITIVE_INFINITY;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                GridPosition cell = new GridPosition(x, y);
                double viaHere = from.at(cell) + to.at(cell);
                if (viaHere < best) {
                    best = viaHere;
                }
            }
        }
        return best;
    }

    /**
     * Checks if a single cell is on a route (within slack tolerance of shortest
     * path).
     *
     * @param cell              the cell to test
     * @param from              travel time field from source
     * @param to                travel time field to destination
     * @param shortestDistance  the shortest distance for this route
     * @return true if the cell is within {@link #ROUTE_SLACK_TICKS} of the
     *         shortest path (or if the route is infinite, always false)
     */
    private static boolean isOnRoute(GridPosition cell, TravelTimeField from, TravelTimeField to,
            double shortestDistance) {
        if (Double.isInfinite(shortestDistance)) {
            return false; // No path exists on this route
        }
        return from.at(cell) + to.at(cell) <= shortestDistance + ROUTE_SLACK_TICKS + EPSILON;
    }
}
