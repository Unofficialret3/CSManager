package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayDeque;
import java.util.ArrayList;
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

    /** The two canonical site zone names, hardcoded the same way {@code
     *  ControlPointComputer#GIVEN_ZONES} hardcodes them — the doorway backtrace
     *  routes around EITHER site and stops rather than enter one, so a hold
     *  position can never land inside a site zone. */
    private static final Set<String> SITE_ZONE_NAMES = Set.of("A_SITE", "B_SITE");

    /** How far past the visibility boundary (the last cell on the backward path
     *  that can still see the staging point) to place the hold position, in ticks
     *  of path step cost — roughly 4-5 cells, since orthogonal movement costs 1
     *  tick/cell. Unsourced placeholder, tunable in gate 4. */
    static final double DOORWAY_BUFFER_TICKS = 5.0;

    /** Defensive cap on {@link #backwardPath}'s length — far longer than any real
     *  spawn-to-site route (Map1-7 are at most ~100x100 cells), so hitting it means
     *  a bug, and {@link #backwardPath} throws rather than truncating silently. */
    static final int MAX_BACKTRACE_STEPS = 2000;

    /**
     * Computes {@code site}'s disjoint entries for {@code side}.
     *
     * @param map              the map to analyze
     * @param site             the site to find entries for
     * @param side             which side's reachability gates entry membership
     * @param sideTravelTime   {@code side}'s travel-time field (must be sized for
     *                         {@code map})
     * @return this site's entries for {@code side}, in first-discovered order;
     *         empty if the site has no frontier cell reachable by {@code side}
     * @throws NullPointerException  if any argument is null
     * @throws IllegalStateException if an entry's doorway backtrace exceeds
     *                               {@link #MAX_BACKTRACE_STEPS} (never expected on
     *                               a real map — see {@link #backwardPath})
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

        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        TravelTimeField siteAvoidingField = reachableFrontier.isEmpty()
                ? null : siteAvoidingField(map, sideTravelTime);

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
            GridPosition holdPosition = computeHoldPosition(map, staging, siteAvoidingField, siteCells, blockers);
            ZoneId derivedId = new ZoneId("__derived:" + site.value() + "_" + side + "_ENTRY_" + index);
            result.add(new SiteEntry(site, side, derivedId, component, staging, holdPosition));
            index++;
        }
        return result;
    }

    /**
     * Builds the field the doorway backtrace descends: travel time from {@code
     * side}'s spawn (the cells where {@code sideTravelTime} is 0), with every step
     * onto a cell of EITHER site charged {@link
     * RotationPathComputer#SITE_AVOIDANCE_COST} extra — the same avoid-but-don't-
     * forbid weighting {@link RotationPathComputer} uses. Descending the raw field
     * would, for about a quarter of real entries, shortcut straight through a
     * site's interior (the side reaches that frontier by crossing the site),
     * leaving no corridor to trace; this field's shortest paths go around a site
     * whenever any route around exists.
     *
     * @param map            the map to compute over
     * @param sideTravelTime {@code side}'s raw travel-time field, used only to find
     *                       the spawn cells (distance 0)
     * @return the site-avoiding travel-time field
     */
    private static TravelTimeField siteAvoidingField(GridMap map, TravelTimeField sideTravelTime) {
        List<GridPosition> spawnCells = new ArrayList<>();
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                GridPosition cell = new GridPosition(x, y);
                if (sideTravelTime.at(cell) == 0.0) {
                    spawnCells.add(cell);
                }
            }
        }
        return TravelTimeComputer.compute(map, spawnCells,
                cell -> isEitherSite(map, cell.x(), cell.y()) ? RotationPathComputer.SITE_AVOIDANCE_COST : 0.0);
    }

    /**
     * Finds one entry's hold position (doorway) by tracing this entry's own
     * shortest path backward from {@code staging} toward {@code side}'s spawn and
     * stepping a small buffer past the point where that path gets out of sight of
     * the site. Tracing one literal route — rather than searching a radius around
     * the frontier — is what keeps the result on THIS entry's own approach
     * corridor: a radius search, however its distance is measured, reaches sibling
     * entries' corridors and other sites' approaches on real maps, and ignores
     * which side it is computing for. See {@link SiteEntry#holdPosition()}.
     *
     * <ol>
     *   <li>{@link #backwardPath}: gradient descent on {@code siteAvoidingField}
     *       from {@code staging} to the spawn, routed around both sites.</li>
     *   <li>The visibility boundary is the LAST path cell that still has line of
     *       sight to ANY of {@code siteCells} — so every cell past it, the hold
     *       included, is out of sight of the whole site.</li>
     *   <li>If that is the path's last cell (the whole route back stays in view of
     *       the site), there is no doorway: return {@code staging}.</li>
     *   <li>Otherwise walk {@link #DOORWAY_BUFFER_TICKS} of step cost further
     *       along the path, stopping early at the path's end, and return that
     *       cell.</li>
     * </ol>
     *
     * @param map               the map to search
     * @param staging           this entry's staging point (the path's start and the
     *                          fallback value)
     * @param siteAvoidingField see {@link #siteAvoidingField}
     * @param siteCells         this entry's site's walkable cells, the LOS targets
     * @param blockers          sight blockers for the LOS checks
     * @return the entry's hold position, or {@code staging} if the backward path
     *         never gets out of sight of the site
     */
    private static GridPosition computeHoldPosition(GridMap map, GridPosition staging,
            TravelTimeField siteAvoidingField, List<GridPosition> siteCells, List<SightBlocker> blockers) {
        List<GridPosition> path = new ArrayList<>();
        List<Double> cumulativeCost = new ArrayList<>();
        backwardPath(map, staging, siteAvoidingField, path, cumulativeCost);

        int boundary = 0;
        for (int i = 1; i < path.size(); i++) {
            if (seesAny(path.get(i), siteCells, blockers)) {
                boundary = i;
            }
        }
        if (boundary == path.size() - 1) {
            return staging;
        }
        double target = cumulativeCost.get(boundary) + DOORWAY_BUFFER_TICKS;
        for (int i = boundary + 1; i < path.size(); i++) {
            if (cumulativeCost.get(i) >= target) {
                return path.get(i);
            }
        }
        return path.get(path.size() - 1);
    }

    /**
     * Whether {@code from} has line of sight to at least one of {@code targets}.
     *
     * @param from     the observer cell
     * @param targets  the cells to look for
     * @param blockers sight blockers to consult
     * @return true if any target is visible from {@code from}
     */
    private static boolean seesAny(GridPosition from, List<GridPosition> targets, List<SightBlocker> blockers) {
        for (GridPosition target : targets) {
            if (LineOfSight.isVisible(from, target, blockers)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Traces the shortest path from {@code start} back toward the source of {@code
     * field} (that side's spawn) by greedy gradient descent: each step moves to the
     * {@link Pathfinder#walkableNeighbors} neighbor with the strictly lowest field
     * value, ties broken by {@code walkableNeighbors}' own fixed direction order
     * (first minimum wins). The value strictly decreases each step, so the walk
     * cannot loop; it stops at a cell with no strictly lower neighbor (the spawn),
     * before stepping onto any cell of either site (only reached when {@code
     * field}'s site avoidance finds no way around), or after {@link
     * #MAX_BACKTRACE_STEPS} steps.
     *
     * @param map            the map to walk
     * @param start          the path's first cell
     * @param field          the field to descend
     * @param path           receives the path, {@code start} first
     * @param cumulativeCost receives, per path cell, the summed {@link
     *                       Pathfinder.Neighbor#stepCost()} from {@code start}
     * @throws IllegalStateException if the walk hits {@link #MAX_BACKTRACE_STEPS}
     *                               — never expected on a real map; failing loudly
     *                               beats silently truncating the path
     */
    private static void backwardPath(GridMap map, GridPosition start, TravelTimeField field,
            List<GridPosition> path, List<Double> cumulativeCost) {
        GridPosition current = start;
        double cost = 0.0;
        path.add(current);
        cumulativeCost.add(cost);
        for (int step = 0; step < MAX_BACKTRACE_STEPS; step++) {
            Pathfinder.Neighbor best = null;
            double bestTicks = field.at(current);
            for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, current)) {
                double ticks = field.at(neighbor.position());
                if (ticks < bestTicks) {
                    best = neighbor;
                    bestTicks = ticks;
                }
            }
            if (best == null || isEitherSite(map, best.position().x(), best.position().y())) {
                return;
            }
            current = best.position();
            cost += best.stepCost();
            path.add(current);
            cumulativeCost.add(cost);
        }
        throw new IllegalStateException("backward path from " + start + " exceeded "
                + MAX_BACKTRACE_STEPS + " steps");
    }

    /**
     * Whether a cell belongs to either canonical site zone.
     *
     * @param map the map to check against
     * @param x   the cell's column
     * @param y   the cell's row
     * @return true if the cell's zone is {@code A_SITE} or {@code B_SITE}
     */
    private static boolean isEitherSite(GridMap map, int x, int y) {
        ZoneId zoneId = map.cellAt(x, y).zoneId();
        return zoneId != null && SITE_ZONE_NAMES.contains(zoneId.value());
    }
}
