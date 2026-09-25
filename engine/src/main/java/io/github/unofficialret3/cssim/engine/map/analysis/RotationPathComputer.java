package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.PathHazard;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Finds the CT rotation path between two sites' staging regions (roadmap gate 2,
 * §2.4) — the path a CT actually takes site-to-site, not through either site's own
 * interior. Interior cells aren't hard-excluded (the map has no notion of "cannot
 * enter this cell for this specific search"); instead they carry a large {@link
 * PathHazard} cost, the same avoid-but-don't-forbid mechanism roadmap H3 already
 * uses for fire.
 */
public final class RotationPathComputer {

    /** Large enough that any detour around a site is cheaper than cutting through
     *  it, on every bundled map's scale. Unsourced placeholder. Package-private so
     *  {@link SiteEntryComputer}'s doorway backtrace routes around sites with the
     *  same weight. */
    static final double SITE_AVOIDANCE_COST = 10_000.0;

    private RotationPathComputer() {
    }

    /**
     * Computes the rotation path between {@code aSite} and {@code bSite}, from the
     * CT entry closest (by its own travel time) to each site.
     *
     * @param map          the map to search
     * @param aSite        the first site
     * @param bSite        the second site
     * @param ctEntriesForA {@code aSite}'s CT-side entries (from {@link
     *                      SiteEntryComputer#compute})
     * @param ctEntriesForB {@code bSite}'s CT-side entries
     * @return the path between the two sites' nearest CT staging points, excluding
     *         both endpoints' sites' own interiors from consideration; empty if
     *         either site has no CT entries, or no path exists
     * @throws NullPointerException if any argument is null
     */
    public static List<GridPosition> compute(GridMap map, ZoneId aSite, ZoneId bSite,
            List<SiteEntry> ctEntriesForA, List<SiteEntry> ctEntriesForB) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(aSite, "aSite");
        Objects.requireNonNull(bSite, "bSite");
        Objects.requireNonNull(ctEntriesForA, "ctEntriesForA");
        Objects.requireNonNull(ctEntriesForB, "ctEntriesForB");
        if (ctEntriesForA.isEmpty() || ctEntriesForB.isEmpty()) {
            return List.of();
        }

        Set<GridPosition> aSiteCells = Set.copyOf(map.walkableCellsInZone(aSite));
        Set<GridPosition> bSiteCells = Set.copyOf(map.walkableCellsInZone(bSite));
        PathHazard avoidBothSites = cell -> (aSiteCells.contains(cell) || bSiteCells.contains(cell))
                ? SITE_AVOIDANCE_COST : 0.0;

        GridPosition fromA = ctEntriesForA.get(0).stagingPoint();
        GridPosition fromB = ctEntriesForB.get(0).stagingPoint();
        return Pathfinder.findPath(map, fromA, fromB, List.of(avoidBothSites)).orElse(List.of());
    }
}
