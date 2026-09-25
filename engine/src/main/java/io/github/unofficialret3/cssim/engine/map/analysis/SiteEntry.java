package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * One disjoint approach into a site, from one side (roadmap gate 2, §2.2) — a
 * connected component of that site's frontier, reachable predominantly via {@code
 * side}'s travel-time field.
 *
 * @param site         the site this entry leads into
 * @param side         which side this entry is computed for — {@link Side#T}
 *                     entries and {@link Side#CT} entries are independent sets, and
 *                     retake eligibility (roadmap gate 2, §1) only ever counts
 *                     {@link Side#CT} entries
 * @param derivedZoneId this entry's addressable {@link ZoneId}, registered via
 *                      {@link io.github.unofficialret3.cssim.engine.map.GridMap#withDerivedZones}
 * @param cells        this entry's frontier cells (non-empty)
 * @param stagingPoint the frontier cell with the lowest travel time to reach without
 *                     entering the site — the natural last stop before peeking in;
 *                     must be one of {@code cells}
 * @param holdPosition the doorway — a cell on this entry's own shortest path from
 *                     {@code stagingPoint} back toward {@code side}'s spawn (routed
 *                     around both sites' interiors), about 5 ticks past the last
 *                     cell on that path that can still see any cell of {@code site}
 *                     (so it is out of sight of the whole site; stops short at the
 *                     path's end); equals {@code stagingPoint} when the whole path
 *                     back stays in sight of the site
 */
public record SiteEntry(ZoneId site, Side side, ZoneId derivedZoneId, List<GridPosition> cells,
        GridPosition stagingPoint, GridPosition holdPosition) {

    /**
     * Validates this entry.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  cells}, is null
     * @throws IllegalArgumentException if {@code cells} is empty, or {@code
     *                                  stagingPoint} is not one of {@code cells}
     */
    public SiteEntry {
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(derivedZoneId, "derivedZoneId");
        cells = List.copyOf(Objects.requireNonNull(cells, "cells"));
        Objects.requireNonNull(stagingPoint, "stagingPoint");
        Objects.requireNonNull(holdPosition, "holdPosition");
        if (cells.isEmpty()) {
            throw new IllegalArgumentException("cells must not be empty");
        }
        if (!cells.contains(stagingPoint)) {
            throw new IllegalArgumentException("stagingPoint must be one of cells");
        }
    }

    /**
     * This entry's choke width — how many frontier cells it spans; a narrower
     * entry is a tighter chokepoint. Used by retake-angle-separation checks.
     *
     * @return the number of frontier cells in this entry
     */
    public int chokeWidth() {
        return cells.size();
    }
}
