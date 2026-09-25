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
 * Finds the map's control point — the non-site, non-spawn zone that sits on the
 * most of the four canonical T-to-A/T-to-B/CT-to-A/CT-to-B shortest routes (roadmap
 * gate 2, §2.3). Below {@link #ROUTE_THRESHOLD} routes, there is explicitly no
 * control point — never a fallback guess at the largest zone. Routes are measured
 * with a tolerance ({@link #ROUTE_SLACK_TICKS}): a cell is on a route if its
 * combined distance from source and destination is within slack of that route's
 * shortest-possible distance, not necessarily the exact shortest.
 */
public final class ControlPointComputer {

    /** A candidate must sit on at least this many of the four canonical routes to
     *  count as a real control point (3 of 4 — must engage both teams' approaches,
     *  not just one team's fork between sites). Unsourced placeholder, tunable in
     *  gate 4 alongside the rest of this package's thresholds. */
    static final int ROUTE_THRESHOLD = 3;

    /** Tolerance (ticks) for accepting a cell as being on a route: a cell is on a
     *  route if its combined distance is within this many ticks of that route's
     *  shortest possible distance, allowing for branching map geometry where exact
     *  shortest paths diverge. Unsourced placeholder, tunable in gate 4 alongside
     *  the rest of this package's thresholds. */
    static final int ROUTE_SLACK_TICKS = 80;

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
     * @return the control point zone, or {@link Optional#empty()} if no cluster of
     *         cells reaches {@link #ROUTE_THRESHOLD} or if the largest cluster
     *         cannot be attributed to a named zone
     * @throws NullPointerException if any argument is null
     */
    public static Optional<ZoneId> compute(GridMap map, TravelTimeField tField, TravelTimeField ctField,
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

        Set<String> excluded = Set.of("T_SPAWN", "CT_SPAWN", "A_SITE", "B_SITE");

        // Compute route membership for every walkable cell
        Set<GridPosition> candidateCells = new LinkedHashSet<>();
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                var cell = map.cellAt(x, y);
                if (!cell.walkable()) {
                    continue;
                }
                // Skip cells belonging to the 4 given zones
                if (cell.zoneId() != null && excluded.contains(cell.zoneId().value())) {
                    continue;
                }
                GridPosition pos = new GridPosition(x, y);
                boolean onTA = isOnRoute(pos, tField, aField, tToA);
                boolean onTB = isOnRoute(pos, tField, bField, tToB);
                boolean onCTA = isOnRoute(pos, ctField, aField, ctToA);
                boolean onCTB = isOnRoute(pos, ctField, bField, ctToB);

                // Bidirectional gate: must have engagement from both T and CT sides
                boolean hasTSideEngagement = onTA || onTB;
                boolean hasCTSideEngagement = onCTA || onCTB;
                if (!hasTSideEngagement || !hasCTSideEngagement) {
                    continue; // Not a genuine chokepoint
                }

                // Count routes for threshold check
                int count = 0;
                if (onTA) count++;
                if (onTB) count++;
                if (onCTA) count++;
                if (onCTB) count++;

                if (count >= ROUTE_THRESHOLD) {
                    candidateCells.add(pos);
                }
            }
        }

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

        // Find the largest cluster
        List<GridPosition> largestCluster = clusters.get(0);
        for (List<GridPosition> cluster : clusters) {
            if (cluster.size() > largestCluster.size()) {
                largestCluster = cluster;
            }
        }

        // Attribute the largest cluster to the most-represented zone name
        Map<ZoneId, Integer> zoneCounts = new LinkedHashMap<>();
        for (GridPosition cell : largestCluster) {
            var cellZone = map.cellAt(cell.x(), cell.y()).zoneId();
            if (cellZone != null && !excluded.contains(cellZone.value())) {
                zoneCounts.put(cellZone, zoneCounts.getOrDefault(cellZone, 0) + 1);
            }
        }

        if (zoneCounts.isEmpty()) {
            return Optional.empty();
        }

        // Find zone with maximum count (first order wins ties for determinism)
        ZoneId bestZone = null;
        int maxCount = 0;
        for (Map.Entry<ZoneId, Integer> entry : zoneCounts.entrySet()) {
            if (entry.getValue() > maxCount) {
                maxCount = entry.getValue();
                bestZone = entry.getKey();
            }
        }
        return Optional.of(bestZone);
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
