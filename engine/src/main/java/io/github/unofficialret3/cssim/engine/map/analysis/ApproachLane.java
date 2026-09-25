package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * One visible opening on a route toward a position, weighted by how early a T
 * could arrive through it (roadmap gate 2, §2.6) — computed and exposed for
 * visualization only in gate 2; not consumed by facing (see the design doc's §0
 * scope boundary and {@code FACING-prework.md} §1 step 7).
 *
 * @param towardPosition the position this lane leads toward
 * @param opening        the visible opening cell
 * @param earliestTArrivalTicks how early a T could arrive at {@code opening},
 *                              in ticks; lower means this lane matters more
 */
public record ApproachLane(GridPosition towardPosition, GridPosition opening, double earliestTArrivalTicks) {

    /**
     * Validates this lane.
     *
     * @throws NullPointerException     if {@code towardPosition} or {@code opening}
     *                                  is null
     * @throws IllegalArgumentException if {@code earliestTArrivalTicks} is negative
     *                                  or not finite
     */
    public ApproachLane {
        Objects.requireNonNull(towardPosition, "towardPosition");
        Objects.requireNonNull(opening, "opening");
        if (!Double.isFinite(earliestTArrivalTicks) || earliestTArrivalTicks < 0) {
            throw new IllegalArgumentException("earliestTArrivalTicks must be finite and nonnegative");
        }
    }
}
