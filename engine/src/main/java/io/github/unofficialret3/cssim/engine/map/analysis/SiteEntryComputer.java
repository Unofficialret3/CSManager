package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Derives a site's disjoint approach entries and each one's staging point from map
 * geometry alone (roadmap gate 2, §2.2) — no distance metric, no authored hints:
 * two frontier cells belong to the same entry iff a chain of frontier cells,
 * adjacent 4-directionally, connects them.
 */
public final class SiteEntryComputer {

    private SiteEntryComputer() {
    }

    // N, E, S, W - fixed order, matching this analyzer's other deterministic scans.
    private static final int[][] DIRECTIONS_4 = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /**
     * Computes {@code site}'s disjoint entries for {@code side}.
     *
     * @param map           the map to analyze
     * @param site          the site to find entries for
     * @param side          which side's reachability gates entry membership
     * @param sideTravelTime {@code side}'s travel-time field (must be sized for
     *                       {@code map})
     * @return this site's entries for {@code side}, in first-discovered order;
     *         empty if the site has no frontier cell reachable by {@code side}
     * @throws NullPointerException if any argument is null
     */
    public static List<SiteEntry> compute(GridMap map, ZoneId site, Side side, TravelTimeField sideTravelTime) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(sideTravelTime, "sideTravelTime");

        List<GridPosition> siteCells = map.walkableCellsInZone(site);
        Set<GridPosition> siteCellSet = new LinkedHashSet<>(siteCells);
        Set<GridPosition> reachableFrontier = new LinkedHashSet<>();
        for (GridPosition siteCell : siteCells) {
            for (int[] direction : DIRECTIONS_4) {
                int nx = siteCell.x() + direction[0];
                int ny = siteCell.y() + direction[1];
                if (nx < 0 || nx >= map.width() || ny < 0 || ny >= map.height()) {
                    continue;
                }
                GridPosition candidate = new GridPosition(nx, ny);
                if (siteCellSet.contains(candidate) || !map.cellAt(nx, ny).walkable()) {
                    continue;
                }
                if (Double.isFinite(sideTravelTime.at(candidate))) {
                    reachableFrontier.add(candidate);
                }
            }
        }

        boolean[][] visited = new boolean[map.height()][map.width()];
        List<SiteEntry> result = new ArrayList<>();
        int index = 0;
        for (GridPosition seed : reachableFrontier) {
            if (visited[seed.y()][seed.x()]) {
                continue;
            }
            List<GridPosition> component = new ArrayList<>();
            ArrayDeque<GridPosition> queue = new ArrayDeque<>();
            queue.add(seed);
            visited[seed.y()][seed.x()] = true;
            while (!queue.isEmpty()) {
                GridPosition current = queue.poll();
                component.add(current);
                for (int[] direction : DIRECTIONS_4) {
                    GridPosition neighbor = new GridPosition(current.x() + direction[0], current.y() + direction[1]);
                    if (neighbor.x() < 0 || neighbor.x() >= map.width()
                            || neighbor.y() < 0 || neighbor.y() >= map.height()) {
                        continue;
                    }
                    if (visited[neighbor.y()][neighbor.x()] || !reachableFrontier.contains(neighbor)) {
                        continue;
                    }
                    visited[neighbor.y()][neighbor.x()] = true;
                    queue.add(neighbor);
                }
            }
            GridPosition staging = component.get(0);
            for (GridPosition cell : component) {
                if (sideTravelTime.at(cell) < sideTravelTime.at(staging)) {
                    staging = cell;
                }
            }
            ZoneId derivedId = new ZoneId("__derived:" + site.value() + "_" + side + "_ENTRY_" + index);
            result.add(new SiteEntry(site, side, derivedId, component, staging));
            index++;
        }
        return result;
    }
}
