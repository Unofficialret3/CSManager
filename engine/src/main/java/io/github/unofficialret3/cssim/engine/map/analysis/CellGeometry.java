package io.github.unofficialret3.cssim.engine.map.analysis;

/**
 * The exhaustive static geometric facts {@link SpatialAtlas} records for one walkable
 * cell (roadmap §2.1-B) — deliberately geometry only: no action, role weight, hazard
 * or damage-modifier value ever lives here. A cell's {@link #FLAG_COVER} bit is a
 * physical fact ("sight-blocking and walkable"), not a promise of reduced damage; the
 * action evaluator (Task 3+) alone turns geometry into desirability.
 *
 * @param component         this cell's connectivity component ID — the minimum
 *                          row-major world cell ID of any cell reachable from this one
 *                          via {@link io.github.unofficialret3.cssim.engine.map.Pathfinder#walkableNeighbors}
 * @param flags             a bitmask of {@link #FLAG_SIGHT_BLOCKING}, {@link
 *                          #FLAG_COVER}, {@link #FLAG_ZONED} and {@link #FLAG_ISOLATED}
 * @param clearanceCells    the Chebyshev-grid distance, in cells, from this cell to
 *                          the nearest non-walkable geometry or map boundary — a
 *                          conservative padded-boundary flood, see {@link
 *                          SpatialAtlasComputer}
 * @param neighborCount     the number of walkable 8-directional neighbors reachable in
 *                          one step (raw immediate movement degree, 0-8)
 * @param escapeBranchCount the number of the (up to four) cardinal directions whose
 *                          bounded local flood reaches enough distinct cells to count
 *                          as a real escape branch rather than a small dead-end pocket
 *                          — an explicit local approximation of escape connectivity,
 *                          not global vertex connectivity; see {@link
 *                          SpatialAtlasComputer#ESCAPE_FLOOD_RADIUS}/{@link
 *                          SpatialAtlasComputer#ESCAPE_BRANCH_MIN_CELLS}
 */
public record CellGeometry(int component, int flags, double clearanceCells, int neighborCount, int escapeBranchCount) {

    /** Set when this cell blocks sight ({@link io.github.unofficialret3.cssim.engine.map.Cell#blocksSight()}). */
    public static final int FLAG_SIGHT_BLOCKING = 1;
    /** Set when this cell is cover ({@link io.github.unofficialret3.cssim.engine.map.Cell#cover()}). */
    public static final int FLAG_COVER = 1 << 1;
    /** Set when this cell has an authored zone (excludes derived zones, which are a
     *  {@link SpatialObjectives} concept independent of atlas geometry). */
    public static final int FLAG_ZONED = 1 << 2;
    /** Set when this cell's connectivity component has exactly one member — it is
     *  reachable from nowhere else and can reach nowhere else. */
    public static final int FLAG_ISOLATED = 1 << 3;

    /**
     * Validates this record's fields.
     *
     * @throws IllegalArgumentException if {@code component} is negative, {@code
     *                                   clearanceCells} is negative or non-finite, or
     *                                   {@code neighborCount}/{@code escapeBranchCount}
     *                                   is outside its valid range
     */
    public CellGeometry {
        if (component < 0) {
            throw new IllegalArgumentException("component must be nonnegative");
        }
        if (!Double.isFinite(clearanceCells) || clearanceCells < 0) {
            throw new IllegalArgumentException("clearanceCells must be finite and nonnegative");
        }
        if (neighborCount < 0 || neighborCount > 8) {
            throw new IllegalArgumentException("neighborCount must be in [0, 8]");
        }
        if (escapeBranchCount < 0 || escapeBranchCount > 4) {
            throw new IllegalArgumentException("escapeBranchCount must be in [0, 4]");
        }
    }

    /**
     * Returns whether a flag bit is set.
     *
     * @param flag one of this class's {@code FLAG_*} constants
     * @return true if {@link #flags()} has that bit set
     */
    public boolean hasFlag(int flag) {
        return (flags & flag) != 0;
    }
}
