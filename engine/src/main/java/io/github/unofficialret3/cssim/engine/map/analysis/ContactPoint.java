package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * The earliest tick a T-reachable cell and a CT-reachable cell could see each other
 * (roadmap gate 2, §2.5) — {@code max(tArrival, ctArrival)} minimized over every
 * line-of-sight-connected pair the analyzer considered, not merely where two routes
 * geometrically cross.
 *
 * @param tCell  the T-side cell of this contact pair
 * @param ctCell the CT-side cell of this contact pair
 * @param tick   the earliest tick either side could actually be looking at the
 *               other here
 */
public record ContactPoint(GridPosition tCell, GridPosition ctCell, int tick) {

    /**
     * Validates this contact point.
     *
     * @throws NullPointerException     if {@code tCell} or {@code ctCell} is null
     * @throws IllegalArgumentException if {@code tick} is negative
     */
    public ContactPoint {
        Objects.requireNonNull(tCell, "tCell");
        Objects.requireNonNull(ctCell, "ctCell");
        if (tick < 0) {
            throw new IllegalArgumentException("tick must be nonnegative, was " + tick);
        }
    }
}
