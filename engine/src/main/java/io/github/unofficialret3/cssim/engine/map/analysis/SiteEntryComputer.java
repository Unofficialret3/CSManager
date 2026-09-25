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
import java.util.Map;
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
     *  ControlPointComputer#GIVEN_ZONES} hardcodes them — a doorway candidate must
     *  never be a cell belonging to EITHER site, not just the site this particular
     *  entry happens to be for, or the search can wander through one site's open
     *  interior and surface a "hold position" that's actually inside the other
     *  site. */
    private static final Set<String> SITE_ZONE_NAMES = Set.of("A_SITE", "B_SITE");

    /** Bound on the doorway flood-fill's reach past the frontier, in ticks of the
     *  search's own entry-local distance field (distance from THIS entry's frontier
     *  cells, not from the site or from spawn — see {@link #compute}'s use of
     *  {@link GridMap#withDerivedZones}): generous enough to cross a real corridor
     *  and find a genuine visibility break, without letting the search wander far
     *  from the entry it belongs to. 80 ticks (roughly 80 cells of orthogonal
     *  movement) was chosen empirically against Map1-7: comfortably larger than any
     *  single doorway-to-visibility-boundary span observed on those maps, while
     *  still small enough that a hold position never lands outside its own entry's
     *  immediate corridor. Unsourced placeholder, tunable in gate 4 alongside the
     *  rest of this package's thresholds (see {@link
     *  ControlPointComputer#ROUTE_SLACK_TICKS} for the same convention). */
    static final double DOORWAY_SEARCH_MAX_TICKS = 80.0;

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
     *                         {@code map}); kept for API stability with {@link
     *                         MapAnalyzer}'s call sites and validated like every
     *                         other argument, but the doorway search itself now
     *                         measures distance from each entry's OWN frontier
     *                         (computed internally per entry) rather than distance
     *                         from the site — see {@link SiteEntry#holdPosition()}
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
            TravelTimeField localFrontierField = entryLocalDistanceField(map, site, side, index, component);
            GridPosition holdPosition = computeHoldPosition(map, component, staging, sideTravelTime,
                    localFrontierField, blockers);
            ZoneId derivedId = new ZoneId("__derived:" + site.value() + "_" + side + "_ENTRY_" + index);
            result.add(new SiteEntry(site, side, derivedId, component, staging, holdPosition));
            index++;
        }
        return result;
    }

    /**
     * Builds the entry-local distance field the doorway search walks against:
     * distance from THIS entry's own frontier {@code cells}, not from the site.
     * Registers a throwaway derived zone (never exposed beyond this method) so
     * {@link TravelTimeComputer} can run its ordinary multi-source Dijkstra from
     * exactly that cell set — the same technique {@link GridMap#withDerivedZones}
     * exists to support. Fixes the earlier version's bug where a site-wide distance
     * field let the doorway search span most of an open map, since site-relative
     * distance can grow arbitrarily slowly while walking around a large connected
     * room.
     *
     * @param map       the map to analyze
     * @param site      the site this entry belongs to (only used to name the
     *                  throwaway zone uniquely)
     * @param side      this entry's side (only used to name the throwaway zone)
     * @param index     this entry's index among {@code site}/{@code side}'s
     *                  entries (only used to name the throwaway zone)
     * @param frontierCells this entry's frontier cells, the field's sources
     * @return distance in ticks from {@code frontierCells}, {@link
     *         Double#POSITIVE_INFINITY} for any cell unreachable from them
     */
    private static TravelTimeField entryLocalDistanceField(GridMap map, ZoneId site, Side side, int index,
            List<GridPosition> frontierCells) {
        ZoneId localZoneId = new ZoneId("__doorway_local:" + site.value() + "_" + side + "_" + index);
        GridMap localMap = map.withDerivedZones(Map.of(localZoneId, frontierCells));
        return TravelTimeComputer.compute(localMap, localZoneId);
    }

    /**
     * Finds one entry's hold position (doorway): a real position further back in the
     * corridor than {@code stagingPoint}, out of sight of the site and ready to
     * react rather than sitting at the visibility boundary. Implements the
     * flood-fill/LOS-boundary/buffer algorithm documented on {@link SiteEntry
     * #holdPosition()}.
     *
     * @param map              the map to search
     * @param component        this entry's frontier cells
     * @param staging          this entry's staging point (the fallback value)
     * @param sideTravelTime   {@code side}'s travel-time field, gating flood-fill
     *                         reachability exactly like the frontier itself
     * @param localFrontierField distance from THIS entry's own frontier — both the
     *                         flood-fill's bound and the buffer's unit
     * @param blockers         sight blockers for the LOS checks against {@code
     *                         component}'s cells
     * @return the entry's hold position, or {@code staging} if no candidate cell
     *         qualifies
     */
    private static GridPosition computeHoldPosition(GridMap map, List<GridPosition> component, GridPosition staging,
            TravelTimeField sideTravelTime, TravelTimeField localFrontierField, List<SightBlocker> blockers) {
        List<GridPosition> candidates = floodFillCandidates(map, component, sideTravelTime, localFrontierField);
        if (candidates.isEmpty()) {
            return staging;
        }

        List<GridPosition> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator.comparingDouble((GridPosition p) -> localFrontierField.at(p))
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
                lastVisibleTicks = localFrontierField.at(candidate);
            }
        }

        double visibilityBoundaryTicks;
        if (lastVisibleTicks != null) {
            visibilityBoundaryTicks = lastVisibleTicks;
        } else {
            // No candidate has LOS to any frontier cell at all - geometrically
            // unusual (the very first cell past the frontier already can't see it)
            // but possible; the frontier's own distance from itself is 0, i.e.
            // "immediately out of sight."
            visibilityBoundaryTicks = 0.0;
        }

        double targetTicks = visibilityBoundaryTicks + DOORWAY_BUFFER_TICKS;

        GridPosition best = null;
        double bestDiff = Double.POSITIVE_INFINITY;
        boolean anyAtOrBeyondTarget = false;
        for (GridPosition candidate : sorted) {
            double distance = localFrontierField.at(candidate);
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
     * both sites, along walkable 4-directional adjacency gated the same way frontier
     * cells are gated (reachable per {@code sideTravelTime}) and bounded by {@link
     * #DOORWAY_SEARCH_MAX_TICKS} of {@code localFrontierField}. The frontier cells
     * themselves are never included in the result, and neither is any cell
     * belonging to {@link #SITE_ZONE_NAMES} — this entry's own site AND the other
     * site, so the search can never surface a "hold position" inside either site's
     * interior even if an open room lets the flood-fill reach one.
     *
     * @param map              the map to search
     * @param component        this entry's frontier cells (the flood-fill's seeds)
     * @param sideTravelTime   {@code side}'s travel-time field
     * @param localFrontierField distance from this entry's own frontier, this
     *                         search's ordering and bound
     * @return every candidate cell found, in flood-fill discovery order
     */
    private static List<GridPosition> floodFillCandidates(GridMap map, List<GridPosition> component,
            TravelTimeField sideTravelTime, TravelTimeField localFrontierField) {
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
                if (!map.cellAt(nx, ny).walkable() || isEitherSite(map, nx, ny)) {
                    continue;
                }
                GridPosition neighbor = new GridPosition(nx, ny);
                if (!Double.isFinite(sideTravelTime.at(neighbor))) {
                    continue;
                }
                if (localFrontierField.at(neighbor) > DOORWAY_SEARCH_MAX_TICKS) {
                    continue;
                }
                visited[ny][nx] = true;
                candidates.add(neighbor);
                queue.add(neighbor);
            }
        }
        return candidates;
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
