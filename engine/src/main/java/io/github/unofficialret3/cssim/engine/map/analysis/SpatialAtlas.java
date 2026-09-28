package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * An immutable exhaustive static atlas of every walkable cell on one map (roadmap
 * §2.1-B): stable row-major world cell IDs, connected components, bounded directional
 * approach opportunities, and per-cell clearance/escape-connectivity facts. Built
 * offline by {@link SpatialAtlasComputer}, serialized by {@link SpatialAtlasJson}, and
 * shared read-only across rounds/matches by {@link SpatialAtlasRepository}.
 *
 * World cell IDs are {@code y * width + x} — the same row-major convention as every
 * other engine array indexed {@code [y][x]} — so an ID a caller already holds (e.g.
 * from a prior tick) remains valid after the observer moves, as long as the map itself
 * hasn't changed. IDs are dense over the walkable subset only: a non-walkable or
 * out-of-bounds coordinate has no cell ID.
 *
 * Deliberately excludes objective/travel content ({@link SpatialObjectives}'s job) and
 * any action/role/hazard desirability (Task 3+'s job): this class is pure static
 * geometry, reusable unmodified regardless of which templates or objectives a round
 * installs.
 */
public final class SpatialAtlas {

    /** Fixed number of directional stencil sectors per cell — see {@link
     *  SpatialAtlasComputer#APPROACH_SECTORS}. */
    static final int APPROACH_SECTORS = SpatialAtlasComputer.APPROACH_SECTORS;

    private final SpatialIdentity identity;
    private final int width;
    private final int height;
    private final int[] denseIndex; // size width*height; compact walkable index, or -1
    private final int[] worldIdByCompact; // size cellCount; compact -> world cell id
    private final int[] componentByCompact; // world id of each cell's component root
    private final int[] flagsByCompact;
    private final double[] clearanceByCompact;
    private final int[] neighborCountByCompact;
    private final int[] escapeBranchByCompact;
    private final int[] approachAnchorByCompactAndSector; // size cellCount*SECTORS; -1 if absent
    private final double[] approachRangeByCompactAndSector;
    private final boolean[] approachBoundaryByCompactAndSector;

    /**
     * Package-private: only {@link SpatialAtlasComputer} and {@link SpatialAtlasJson}
     * construct an atlas, each having already validated or computed every array.
     */
    SpatialAtlas(SpatialIdentity identity, int width, int height, int[] denseIndex, int[] worldIdByCompact,
            int[] componentByCompact, int[] flagsByCompact, double[] clearanceByCompact,
            int[] neighborCountByCompact, int[] escapeBranchByCompact, int[] approachAnchorByCompactAndSector,
            double[] approachRangeByCompactAndSector, boolean[] approachBoundaryByCompactAndSector) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.width = width;
        this.height = height;
        this.denseIndex = denseIndex;
        this.worldIdByCompact = worldIdByCompact;
        this.componentByCompact = componentByCompact;
        this.flagsByCompact = flagsByCompact;
        this.clearanceByCompact = clearanceByCompact;
        this.neighborCountByCompact = neighborCountByCompact;
        this.escapeBranchByCompact = escapeBranchByCompact;
        this.approachAnchorByCompactAndSector = approachAnchorByCompactAndSector;
        this.approachRangeByCompactAndSector = approachRangeByCompactAndSector;
        this.approachBoundaryByCompactAndSector = approachBoundaryByCompactAndSector;
    }

    /**
     * Returns the identity stamp this atlas was built or validated against.
     * @return this atlas's schema/analyzer/geometry/movement/LOS identity
     */
    public SpatialIdentity identity() {
        return identity;
    }

    /**
     * Returns the width of the map this atlas was computed from.
     * @return the source map's width, in cells
     */
    public int width() {
        return width;
    }

    /**
     * Returns the height of the map this atlas was computed from.
     * @return the source map's height, in cells
     */
    public int height() {
        return height;
    }

    /**
     * Returns how many walkable cells this atlas covers (every walkable cell of the map).
     * @return the total number of walkable cells this atlas covers
     */
    public int cellCount() {
        return worldIdByCompact.length;
    }

    /**
     * Returns a cell's stable world cell ID.
     *
     * @param cell the grid coordinate to look up
     * @return {@code cell.y() * width() + cell.x()} if {@code cell} is walkable and in
     *         bounds; {@code -1} if it is out of bounds or not walkable
     * @throws NullPointerException if {@code cell} is null
     */
    public int cellId(GridPosition cell) {
        Objects.requireNonNull(cell, "cell");
        if (cell.x() < 0 || cell.x() >= width || cell.y() < 0 || cell.y() >= height) {
            return -1;
        }
        int worldId = cell.y() * width + cell.x();
        return denseIndex[worldId] < 0 ? -1 : worldId;
    }

    /**
     * Returns the grid coordinate a world cell ID names.
     *
     * @param cellId a world cell ID, as returned by {@link #cellId}
     * @return the corresponding grid coordinate
     * @throws IllegalArgumentException if {@code cellId} is out of range or names a
     *                                   non-walkable cell
     */
    public GridPosition cell(int cellId) {
        int compact = compactIndex(cellId);
        return new GridPosition(cellId % width, cellId / width);
    }

    /**
     * Returns a cell's connectivity component ID.
     *
     * @param cellId a world cell ID
     * @return the minimum world cell ID of any cell reachable from {@code cellId}
     * @throws IllegalArgumentException if {@code cellId} is out of range or names a
     *                                   non-walkable cell
     */
    public int component(int cellId) {
        int compact = compactIndex(cellId);
        return componentByCompact[compact];
    }

    /**
     * Returns whether a world cell ID names a walkable cell this atlas covers, without
     * throwing for an invalid ID — the non-throwing legality check {@link
     * SpatialDiscovery} uses for candidate/commitment/critical-ID validation.
     *
     * @param cellId a world cell ID to check
     * @return true if {@code cellId} is in range and walkable
     */
    public boolean isWalkableCellId(int cellId) {
        return cellId >= 0 && cellId < denseIndex.length && denseIndex[cellId] >= 0;
    }

    /**
     * Returns whether two cells belong to the same connectivity component — i.e.
     * whether a walkable path connects them, without running a search.
     *
     * @param firstId  a world cell ID
     * @param secondId a world cell ID
     * @return true if both cells share a connectivity component
     * @throws IllegalArgumentException if either ID is out of range or non-walkable
     */
    public boolean reachable(int firstId, int secondId) {
        return component(firstId) == component(secondId);
    }

    /**
     * Returns a cell's static geometric facts.
     *
     * @param cellId a world cell ID
     * @return the cell's {@link CellGeometry}
     * @throws IllegalArgumentException if {@code cellId} is out of range or non-walkable
     */
    public CellGeometry geometry(int cellId) {
        int compact = compactIndex(cellId);
        return new CellGeometry(componentByCompact[compact], flagsByCompact[compact],
                clearanceByCompact[compact], neighborCountByCompact[compact], escapeBranchByCompact[compact]);
    }

    /**
     * Returns a cell's directional sight opportunities: at most one per fixed stencil
     * sector, in ascending sector order, each already validated against authoritative
     * {@link io.github.unofficialret3.cssim.engine.map.LineOfSight#isVisible}. See
     * {@link Approach} for this feature's sampled-opportunity caveats.
     *
     * @param cellId a world cell ID
     * @return this cell's approaches, at most {@link SpatialAtlasComputer#APPROACH_SECTORS}
     * @throws IllegalArgumentException if {@code cellId} is out of range or non-walkable
     */
    public List<Approach> approaches(int cellId) {
        int compact = compactIndex(cellId);
        List<Approach> result = new ArrayList<>(APPROACH_SECTORS);
        int base = compact * APPROACH_SECTORS;
        for (int sector = 0; sector < APPROACH_SECTORS; sector++) {
            int anchor = approachAnchorByCompactAndSector[base + sector];
            if (anchor < 0) {
                continue;
            }
            result.add(new Approach(anchor, sector, approachRangeByCompactAndSector[base + sector],
                    approachBoundaryByCompactAndSector[base + sector]));
        }
        return List.copyOf(result);
    }

    /**
     * Returns a conservative upper bound on the heap bytes this atlas retains — field,
     * array and object-header accounting, not a proxy for serialized JSON size (roadmap
     * §2.1-B review clarification). Used by {@link SpatialAtlasRepository} to enforce
     * its 32-MiB active-map cache cap.
     *
     * @return the estimated retained byte count
     */
    public long retainedBytesUpperBound() {
        long n = cellCount();
        long bytes = 64; // this object's own header/field overhead, rounded up
        bytes += 16 + (long) denseIndex.length * 4; // int[] header + elements
        bytes += 16 + n * 4; // worldIdByCompact
        bytes += 16 + n * 4; // componentByCompact
        bytes += 16 + n * 4; // flagsByCompact
        bytes += 16 + n * 8; // clearanceByCompact
        bytes += 16 + n * 4; // neighborCountByCompact
        bytes += 16 + n * 4; // escapeBranchByCompact
        long sectorEntries = n * APPROACH_SECTORS;
        bytes += 16 + sectorEntries * 4; // approach anchors
        bytes += 16 + sectorEntries * 8; // approach ranges
        bytes += 16 + sectorEntries; // approach boundary booleans
        bytes += 128; // identity strings, conservatively
        return bytes;
    }

    private int compactIndex(int cellId) {
        if (cellId < 0 || cellId >= denseIndex.length) {
            throw new IllegalArgumentException("cellId out of range: " + cellId);
        }
        int compact = denseIndex[cellId];
        if (compact < 0) {
            throw new IllegalArgumentException("cellId is not a walkable cell: " + cellId);
        }
        return compact;
    }
}
