package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Finds first-contact timing points between T and CT staging points (roadmap gate
 * 2, §2.5) — bounded to entries' staging points, not every cell pair, matching the
 * design doc's own cost note (§2.9).
 */
public final class ContactPointComputer {

    private ContactPointComputer() {
    }

    /**
     * Computes every visible T-staging/CT-staging pair's contact timing.
     *
     * @param map     the map to check line of sight against
     * @param tEntries T-side entries across both sites
     * @param ctEntries CT-side entries across both sites
     * @param tField  T-side travel time
     * @param ctField CT-side travel time
     * @return contact points for every line-of-sight-connected, reachable-by-both
     *         staging pair, sorted by tick ascending then by T cell then CT cell
     *         (deterministic tie-break, matching this package's other computers)
     * @throws NullPointerException if any argument, or any list element, is null
     */
    public static List<ContactPoint> compute(GridMap map, List<SiteEntry> tEntries, List<SiteEntry> ctEntries,
            TravelTimeField tField, TravelTimeField ctField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(tEntries, "tEntries");
        Objects.requireNonNull(ctEntries, "ctEntries");
        Objects.requireNonNull(tField, "tField");
        Objects.requireNonNull(ctField, "ctField");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        List<ContactPoint> result = new ArrayList<>();
        for (SiteEntry tEntry : tEntries) {
            GridPosition tCell = tEntry.stagingPoint();
            double tArrival = tField.at(tCell);
            if (!Double.isFinite(tArrival)) continue;
            for (SiteEntry ctEntry : ctEntries) {
                GridPosition ctCell = ctEntry.stagingPoint();
                double ctArrival = ctField.at(ctCell);
                if (!Double.isFinite(ctArrival)) continue;
                if (!LineOfSight.isVisible(tCell, ctCell, blockers)) continue;
                int tick = (int) Math.floor(Math.max(tArrival, ctArrival));
                result.add(new ContactPoint(tCell, ctCell, tick));
            }
        }
        result.sort(Comparator.comparingInt(ContactPoint::tick)
                .thenComparingInt(p -> p.tCell().y()).thenComparingInt(p -> p.tCell().x())
                .thenComparingInt(p -> p.ctCell().y()).thenComparingInt(p -> p.ctCell().x()));
        return result;
    }
}
