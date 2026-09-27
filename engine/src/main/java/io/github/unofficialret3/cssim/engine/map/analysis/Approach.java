package io.github.unofficialret3.cssim.engine.map.analysis;

/**
 * One directional sight opportunity from a {@link SpatialAtlas} cell (roadmap
 * §2.1-B) — the farthest walkable, authoritatively visible anchor found along one
 * fixed stencil sector's ray. {@code anchorId} is a stable world-cell row-major ID
 * (see {@link SpatialAtlas#cellId}), the same kind of ID used everywhere else in this
 * package, so an approach anchor survives being looked up again after the observer
 * moves, independent of the observer's own current angular frame.
 *
 * This is a sampled geometric opportunity, not an exhaustive visibility guarantee: the
 * stencil casts a fixed number of rays at fixed angular bins and a fixed maximum
 * range (see {@link SpatialAtlasComputer#APPROACH_SECTORS}/{@link
 * SpatialAtlasComputer#APPROACH_MAX_RANGE_CELLS}), so it can miss a narrow opening
 * that falls between two sampled directions. Callers needing an exact answer for one
 * specific candidate pair must still call {@link
 * io.github.unofficialret3.cssim.engine.map.LineOfSight#isVisible} themselves.
 *
 * @param anchorId          the visible anchor cell's world cell ID
 * @param angularBin        this approach's fixed stencil sector index, {@code
 *                          [0, SpatialAtlasComputer.APPROACH_SECTORS)}
 * @param rangeCells        the straight-line distance from the observer cell to
 *                          {@code anchorId}, in cells
 * @param visibilityBoundary whether the next cell further out along this sector's ray
 *                           becomes occluded or leaves the map — i.e. {@code anchorId}
 *                           is where visibility in this direction actually ends, not
 *                           merely where the stencil's fixed range cap ends
 */
public record Approach(int anchorId, int angularBin, double rangeCells, boolean visibilityBoundary) {

    /**
     * Validates this record's fields.
     *
     * @throws IllegalArgumentException if {@code anchorId} or {@code angularBin} is
     *                                   negative, or {@code rangeCells} is negative or
     *                                   non-finite
     */
    public Approach {
        if (anchorId < 0) {
            throw new IllegalArgumentException("anchorId must be nonnegative");
        }
        if (angularBin < 0) {
            throw new IllegalArgumentException("angularBin must be nonnegative");
        }
        if (!Double.isFinite(rangeCells) || rangeCells < 0) {
            throw new IllegalArgumentException("rangeCells must be finite and nonnegative");
        }
    }
}
