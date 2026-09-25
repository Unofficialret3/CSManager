package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Derives a site's disjoint approach entries, each one's staging point, and each
 * one's hold position (doorway) from map geometry alone (roadmap gate 2, §2.2) — no
 * distance metric, no authored hints: two frontier cells belong to the same entry
 * iff a chain of frontier cells, adjacent 4-directionally, connects them.
 */
public final class SiteEntryComputer {

    private SiteEntryComputer() {
    }

    // N, E, S, W - fixed order, matching this analyzer's other deterministic scans.
    private static final int[][] DIRECTIONS_4 = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /** Bound on the doorway flood-fill's reach past the frontier, in ticks of {@code
     *  siteDistanceField} (distance from the site, not from spawn): generous enough
     *  that no reasonable single-map corridor exhausts it before losing sight of the
     *  site. Unsourced placeholder, tunable in gate 4 alongside the rest of this
     *  package's thresholds (see {@link ControlPointComputer#ROUTE_SLACK_TICKS} for
     *  the same convention). */
    static final double DOORWAY_SEARCH_MAX_TICKS = 300.0;

    /** How far past the visibility boundary (the last cell, walking away from the
     *  frontier, that can still see back into it) to place the hold position, in
     *  ticks — roughly 3-5 cells further back than the visibility boundary, using
     *  tick-cost as a proxy for cell count since orthogonal movement costs ~1
     *  tick/cell. Unsourced placeholder, tunable in gate 4. */
    static final double DOORWAY_BUFFER_TICKS = 5.0;

    /**
     * Computes {@code site}'s disjoint entries for {@code side}.
     *
     * @param map              the map to analyze
     * @param site             the site to find entries for
     * @param side             which side's reachability gates entry membership
     * @param sideTravelTime   {@code side}'s travel-time field (must be sized for
     *                         {@code map})
     * @param siteDistanceField distance-from-{@code site} field (must be sized for
     *                         {@code map}) — used to walk the doorway search away
     *                         from the site and to place each entry's {@link
     *                         SiteEntry#holdPosition()}
     * @return this site's entries for {@code side}, in first-discovered order;
     *         empty if the site has no frontier cell reachable by {@code side}
     * @throws NullPointerException if any argument is null
     */
    public static List<SiteEntry> compute(GridMap map, ZoneId site, Side side, TravelTimeField sideTravelTime,
            TravelTimeField siteDistanceField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(sideTravelTime, "sideTravelTime");
        Objects.requireNonNull(siteDistanceField, "siteDistanceField");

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

        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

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
            GridPosition holdPosition = computeHoldPosition(map, siteCellSet, component, staging, sideTravelTime,
                    siteDistanceField, blockers);
            ZoneId derivedId = new ZoneId("__derived:" + site.value() + "_" + side + "_ENTRY_" + index);
            result.add(new SiteEntry(site, side, derivedId, component, staging, holdPosition));
            index++;
        }
        return result;
    }

    /**
     * Finds one entry's hold position (doorway): a real position further back in the
     * corridor than {@code stagingPoint}, out of sight of the site and ready to
     * react rather than sitting at the visibility boundary. Implements the
     * flood-fill/LOS-boundary/buffer algorithm documented on {@link SiteEntry
     * #holdPosition()}.
     *
     * @param map              the map to search
     * @param siteCellSet      the site's own walkable cells, excluded from the
     *                         flood-fill so it only ever walks away from the site
     * @param component        this entry's frontier cells
     * @param staging          this entry's staging point (the fallback value)
     * @param sideTravelTime   {@code side}'s travel-time field, gating flood-fill
     *                         reachability exactly like the frontier itself
     * @param siteDistanceField distance-from-the-site field, both the flood-fill's
     *                         bound and the buffer's unit
     * @param blockers         sight blockers for the LOS checks against {@code
     *                         component}'s cells
     * @return the entry's hold position, or {@code staging} if no candidate cell
     *         qualifies
     */
    private static GridPosition computeHoldPosition(GridMap map, Set<GridPosition> siteCellSet,
            List<GridPosition> component, GridPosition staging, TravelTimeField sideTravelTime,
            TravelTimeField siteDistanceField, List<SightBlocker> blockers) {
        List<GridPosition> candidates = floodFillCandidates(map, siteCellSet, component, sideTravelTime,
                siteDistanceField);
        if (candidates.isEmpty()) {
            return staging;
        }

        List<GridPosition> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator.comparingDouble((GridPosition p) -> siteDistanceField.at(p))
                .thenComparingInt(GridPosition::y)
                .thenComparingInt(GridPosition::x));

        Double lastVisibleTicks = null;
        for (GridPosition candidate : sorted) {
            boolean visible = false;
            for (GridPosition frontierCell : component) {
                if (LineOfSight.isVisible(candidate, frontierCell, blockers)) {
                    visible = true;
                    break;
                }
            }
            if (visible) {
                lastVisibleTicks = siteDistanceField.at(candidate);
            }
        }

        double visibilityBoundaryTicks;
        if (lastVisibleTicks != null) {
            visibilityBoundaryTicks = lastVisibleTicks;
        } else {
            // No candidate has LOS to any frontier cell at all - geometrically
            // unusual (the very first cell past the frontier already can't see it)
            // but possible; treat the frontier's own (furthest-from-the-site)
            // distance as the boundary, i.e. "immediately out of sight."
            double frontierMax = Double.NEGATIVE_INFINITY;
            for (GridPosition frontierCell : component) {
                frontierMax = Math.max(frontierMax, siteDistanceField.at(frontierCell));
            }
            visibilityBoundaryTicks = frontierMax;
        }

        double targetTicks = visibilityBoundaryTicks + DOORWAY_BUFFER_TICKS;

        GridPosition best = null;
        double bestDiff = Double.POSITIVE_INFINITY;
        boolean anyAtOrBeyondTarget = false;
        for (GridPosition candidate : sorted) {
            double distance = siteDistanceField.at(candidate);
            if (distance >= targetTicks) {
                anyAtOrBeyondTarget = true;
            }
            double diff = Math.abs(distance - targetTicks);
            if (best == null || diff < bestDiff
                    || (diff == bestDiff && (candidate.y() < best.y()
                            || (candidate.y() == best.y() && candidate.x() < best.x())))) {
                best = candidate;
                bestDiff = diff;
            }
        }

        if (!anyAtOrBeyondTarget) {
            return staging;
        }
        return best;
    }

    /**
     * Flood-fills outward from {@code component} (this entry's frontier), away from
     * the site, along walkable 4-directional adjacency gated the same way frontier
     * cells are gated (reachable per {@code sideTravelTime}) and bounded by {@link
     * #DOORWAY_SEARCH_MAX_TICKS} of {@code siteDistanceField}. The frontier cells
     * themselves are never included in the result.
     *
     * @param map              the map to search
     * @param siteCellSet      the site's own walkable cells, never candidates
     * @param component        this entry's frontier cells (the flood-fill's seeds)
     * @param sideTravelTime   {@code side}'s travel-time field
     * @param siteDistanceField distance-from-the-site field, this search's bound
     * @return every candidate cell found, in flood-fill discovery order
     */
    private static List<GridPosition> floodFillCandidates(GridMap map, Set<GridPosition> siteCellSet,
            List<GridPosition> component, TravelTimeField sideTravelTime, TravelTimeField siteDistanceField) {
        boolean[][] visited = new boolean[map.height()][map.width()];
        ArrayDeque<GridPosition> queue = new ArrayDeque<>();
        for (GridPosition frontierCell : component) {
            visited[frontierCell.y()][frontierCell.x()] = true;
            queue.add(frontierCell);
        }
        List<GridPosition> candidates = new ArrayList<>();
        while (!queue.isEmpty()) {
            GridPosition current = queue.poll();
            for (int[] direction : DIRECTIONS_4) {
                int nx = current.x() + direction[0];
                int ny = current.y() + direction[1];
                if (nx < 0 || nx >= map.width() || ny < 0 || ny >= map.height()) {
                    continue;
                }
                if (visited[ny][nx]) {
                    continue;
                }
                GridPosition neighbor = new GridPosition(nx, ny);
                if (!map.cellAt(nx, ny).walkable() || siteCellSet.contains(neighbor)) {
                    continue;
                }
                if (!Double.isFinite(sideTravelTime.at(neighbor))) {
                    continue;
                }
                if (siteDistanceField.at(neighbor) > DOORWAY_SEARCH_MAX_TICKS) {
                    continue;
                }
                visited[ny][nx] = true;
                candidates.add(neighbor);
                queue.add(neighbor);
            }
        }
        return candidates;
    }
}
