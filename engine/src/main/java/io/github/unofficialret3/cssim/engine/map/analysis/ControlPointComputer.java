package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the map's control point — the non-site, non-spawn zone that sits on the
 * most of the four canonical T-to-A/T-to-B/CT-to-A/CT-to-B shortest routes (roadmap
 * gate 2, §2.3). Below {@link #ROUTE_THRESHOLD} routes, there is explicitly no
 * control point — never a fallback guess at the largest zone.
 */
public final class ControlPointComputer {

    /** A candidate must sit on at least this many of the four canonical routes to
     *  count as a real control point (3 of 4 — "on nearly everyone's way," not
     *  merely on one team's way to one site). Unsourced placeholder, tunable in
     *  gate 4 alongside the rest of this package's thresholds. */
    static final int ROUTE_THRESHOLD = 3;
    private static final double EPSILON = 1e-6;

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
     * @return the control point zone, or {@link Optional#empty()} if no zone
     *         reaches {@link #ROUTE_THRESHOLD}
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
        Set<ZoneId> candidates = new LinkedHashSet<>();
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                var cell = map.cellAt(x, y);
                if (cell.walkable() && cell.zoneId() != null && !excluded.contains(cell.zoneId().value())) {
                    candidates.add(cell.zoneId());
                }
            }
        }

        ZoneId best = null;
        int bestCount = 0;
        for (ZoneId candidate : candidates) {
            List<GridPosition> cells = map.walkableCellsInZone(candidate);
            int count = 0;
            if (onRoute(cells, tField, aField, tToA)) count++;
            if (onRoute(cells, tField, bField, tToB)) count++;
            if (onRoute(cells, ctField, aField, ctToA)) count++;
            if (onRoute(cells, ctField, bField, ctToB)) count++;
            if (count > bestCount) {
                best = candidate;
                bestCount = count;
            }
        }
        return bestCount >= ROUTE_THRESHOLD ? Optional.of(best) : Optional.empty();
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

    private static boolean onRoute(List<GridPosition> zoneCells, TravelTimeField from, TravelTimeField to,
            double shortestDistance) {
        if (Double.isInfinite(shortestDistance)) {
            return false; // No path exists on this route
        }
        for (GridPosition cell : zoneCells) {
            if (from.at(cell) + to.at(cell) <= shortestDistance + EPSILON) {
                return true;
            }
        }
        return false;
    }
}
