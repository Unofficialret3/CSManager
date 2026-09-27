package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Computes an exhaustive {@link SpatialAtlas} from a map's authored static geometry
 * (roadmap §2.1-B). Offline/expensive by design — every directional approach is
 * validated against authoritative {@link LineOfSight#isVisible}, so cost is
 * proportional to {@code walkableCells * APPROACH_SECTORS * APPROACH_MAX_RANGE_CELLS}.
 * Callers running this at match-load time should go through {@link
 * SpatialAtlasRepository} instead, which caches results across rounds/matches; direct
 * callers of this class are the offline regeneration CLI and tests only.
 *
 * Reuses {@link Pathfinder#walkableNeighbors} for every connectivity/step decision and
 * {@link LineOfSight#isVisible} (with a {@link StaticSightBlocker}) for every
 * visibility decision — this class never reimplements either rule, so the atlas can
 * never silently diverge from what live movement/perception would actually do.
 */
public final class SpatialAtlasComputer {

    /** Bump when this class's algorithm changes in any way that could change atlas
     *  output — {@link SpatialAtlasJson} refuses to load a stamped file whose
     *  recorded version doesn't match this one. */
    public static final String ANALYZER_VERSION = "1";

    /** Identifies the neighbor/step-cost rule this atlas's connectivity and clearance
     *  features assume: {@link Pathfinder}'s 8-directional, corner-cutting-prevented
     *  walkable-neighbor rule, exactly as {@link Pathfinder#walkableNeighbors} applies it. */
    public static final String MOVEMENT_MODEL = "pathfinder-8dir-corner-block-v1";

    /** Identifies the line-of-sight rule this atlas's directional approach features
     *  were validated against: {@link LineOfSight}'s Bresenham-ray, corner-flank-tested
     *  raycast against a {@link StaticSightBlocker}. */
    public static final String LOS_MODEL = "bresenham-corner-flank-v1";

    /** Fixed number of directional stencil sectors sampled per cell (roadmap §2.1-B:
     *  "a fixed, versioned integer stencil, for example 16 sectors"). Changing this
     *  changes atlas output and requires bumping {@link #ANALYZER_VERSION}. */
    public static final int APPROACH_SECTORS = 16;

    /** Fixed maximum stencil ray range, in cells. Changing this changes atlas output
     *  and requires bumping {@link #ANALYZER_VERSION}. */
    public static final int APPROACH_MAX_RANGE_CELLS = 24;

    /** Bounded local-flood radius (in BFS steps) used to distinguish a real escape
     *  branch from a small dead-end pocket — see {@link CellGeometry#escapeBranchCount()}.
     *  This is an explicit local approximation, not global vertex connectivity. */
    public static final int ESCAPE_FLOOD_RADIUS = 4;

    /** Minimum distinct cells a cardinal direction's bounded flood must reach (beyond
     *  the immediate neighbor, excluding backtracking through the origin) to count as
     *  a real escape branch rather than a dead-end pocket. */
    public static final int ESCAPE_BRANCH_MIN_CELLS = 3;

    // N, E, S, W indices into Pathfinder's own DIRECTIONS ordering (N, NE, E, SE, S,
    // SW, W, NW) - the four cardinal escape-branch candidates.
    private static final int[][] CARDINALS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    // Precomputed once: for each sector, the sequence of (dx, dy) integer ray offsets
    // from r=1 to APPROACH_MAX_RANGE_CELLS, consecutive duplicates removed. Built with
    // StrictMath for cross-platform reproducibility (roadmap 1.1) - this stencil is
    // baked into offline-generated, checked-in artifacts, never recomputed mid-match.
    private static final int[][][] STENCIL = buildStencil();

    private SpatialAtlasComputer() {
    }

    /**
     * Computes an atlas from a map's authored geometry.
     *
     * @param map the map to analyze
     * @return the resulting atlas
     * @throws NullPointerException if {@code map} is null
     */
    public static SpatialAtlas compute(GridMap map) {
        Objects.requireNonNull(map, "map");
        int width = map.width();
        int height = map.height();
        int totalCells = width * height;

        int[] denseIndex = new int[totalCells];
        List<Integer> worldIds = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int worldId = y * width + x;
                if (map.cellAt(x, y).walkable()) {
                    denseIndex[worldId] = worldIds.size();
                    worldIds.add(worldId);
                } else {
                    denseIndex[worldId] = -1;
                }
            }
        }
        int cellCount = worldIds.size();
        int[] worldIdByCompact = new int[cellCount];
        for (int i = 0; i < cellCount; i++) {
            worldIdByCompact[i] = worldIds.get(i);
        }

        int[] componentByCompact = new int[cellCount];
        int[] componentSizeByRootCompact = new int[cellCount];
        boolean[] visited = new boolean[cellCount];
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        for (int start = 0; start < cellCount; start++) {
            if (visited[start]) {
                continue;
            }
            int rootWorldId = worldIdByCompact[start];
            List<Integer> members = new ArrayList<>();
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            visited[start] = true;
            queue.add(start);
            while (!queue.isEmpty()) {
                int compact = queue.poll();
                members.add(compact);
                int worldId = worldIdByCompact[compact];
                GridPosition pos = new GridPosition(worldId % width, worldId / width);
                for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, pos)) {
                    int neighborWorldId = neighbor.position().y() * width + neighbor.position().x();
                    int neighborCompact = denseIndex[neighborWorldId];
                    if (neighborCompact >= 0 && !visited[neighborCompact]) {
                        visited[neighborCompact] = true;
                        queue.add(neighborCompact);
                    }
                }
            }
            for (int member : members) {
                componentByCompact[member] = rootWorldId;
            }
            componentSizeByRootCompact[start] = members.size();
        }

        int[] flagsByCompact = new int[cellCount];
        int[] neighborCountByCompact = new int[cellCount];
        for (int c = 0; c < cellCount; c++) {
            int worldId = worldIdByCompact[c];
            GridPosition pos = new GridPosition(worldId % width, worldId / width);
            var cell = map.cellAt(pos.x(), pos.y());
            int flags = 0;
            if (cell.blocksSight()) {
                flags |= CellGeometry.FLAG_SIGHT_BLOCKING;
            }
            if (cell.cover()) {
                flags |= CellGeometry.FLAG_COVER;
            }
            if (cell.zoneId() != null) {
                flags |= CellGeometry.FLAG_ZONED;
            }
            int rootCompact = denseIndex[componentByCompact[c]];
            if (componentSizeByRootCompact[rootCompact] == 1) {
                flags |= CellGeometry.FLAG_ISOLATED;
            }
            flagsByCompact[c] = flags;
            neighborCountByCompact[c] = Pathfinder.walkableNeighbors(map, pos).size();
        }

        double[] clearanceByCompact = computeClearance(map, denseIndex, worldIdByCompact, width, height);
        int[] escapeBranchByCompact = computeEscapeBranches(map, denseIndex, worldIdByCompact, width);

        int sectorEntries = cellCount * APPROACH_SECTORS;
        int[] approachAnchor = new int[sectorEntries];
        double[] approachRange = new double[sectorEntries];
        boolean[] approachBoundary = new boolean[sectorEntries];
        java.util.Arrays.fill(approachAnchor, -1);
        computeApproaches(map, denseIndex, worldIdByCompact, width, height, blockers,
                approachAnchor, approachRange, approachBoundary);

        SpatialIdentity identity = new SpatialIdentity(SpatialAtlasJson.SCHEMA_VERSION, ANALYZER_VERSION,
                SpatialGeometryDigest.canonicalGeometryHash(map), MOVEMENT_MODEL, LOS_MODEL);

        return new SpatialAtlas(identity, width, height, denseIndex, worldIdByCompact, componentByCompact,
                flagsByCompact, clearanceByCompact, neighborCountByCompact, escapeBranchByCompact,
                approachAnchor, approachRange, approachBoundary);
    }

    /**
     * Multi-source BFS distance to the nearest non-walkable geometry or map boundary,
     * over a virtual grid padded by one ring of "wall" cells on every side so the map
     * edge itself always counts as an occluding boundary, not free space.
     */
    private static double[] computeClearance(GridMap map, int[] denseIndex, int[] worldIdByCompact, int width, int height) {
        int paddedWidth = width + 2;
        int paddedHeight = height + 2;
        int[] dist = new int[paddedWidth * paddedHeight];
        java.util.Arrays.fill(dist, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int py = 0; py < paddedHeight; py++) {
            for (int px = 0; px < paddedWidth; px++) {
                int x = px - 1;
                int y = py - 1;
                boolean isWall = x < 0 || y < 0 || x >= width || y >= height || !map.cellAt(x, y).walkable();
                if (isWall) {
                    int idx = py * paddedWidth + px;
                    dist[idx] = 0;
                    queue.add(idx);
                }
            }
        }
        int[][] eightDir = {{-1, -1}, {0, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}, {0, 1}, {1, 1}};
        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int px = idx % paddedWidth;
            int py = idx / paddedWidth;
            for (int[] d : eightDir) {
                int nx = px + d[0];
                int ny = py + d[1];
                if (nx < 0 || ny < 0 || nx >= paddedWidth || ny >= paddedHeight) {
                    continue;
                }
                int nIdx = ny * paddedWidth + nx;
                if (dist[nIdx] < 0) {
                    dist[nIdx] = dist[idx] + 1;
                    queue.add(nIdx);
                }
            }
        }
        double[] clearance = new double[worldIdByCompact.length];
        for (int c = 0; c < worldIdByCompact.length; c++) {
            int worldId = worldIdByCompact[c];
            int x = worldId % width;
            int y = worldId / width;
            clearance[c] = dist[(y + 1) * paddedWidth + (x + 1)];
        }
        return clearance;
    }

    /**
     * For each walkable cell, counts how many of the four cardinal directions lead to
     * a "real" escape branch: the immediate neighbor is walkable, and a bounded flood
     * from it (excluding the origin cell, so it can't count backtracking through the
     * observer as a second branch) reaches at least {@link #ESCAPE_BRANCH_MIN_CELLS}
     * distinct cells within {@link #ESCAPE_FLOOD_RADIUS} steps.
     */
    private static int[] computeEscapeBranches(GridMap map, int[] denseIndex, int[] worldIdByCompact, int width) {
        int cellCount = worldIdByCompact.length;
        int[] result = new int[cellCount];
        boolean[] visited = new boolean[cellCount];
        List<Integer> touched = new ArrayList<>();
        for (int c = 0; c < cellCount; c++) {
            int worldId = worldIdByCompact[c];
            int ox = worldId % width;
            int oy = worldId / width;
            int branches = 0;
            for (int[] dir : CARDINALS) {
                int nx = ox + dir[0];
                int ny = oy + dir[1];
                if (nx < 0 || ny < 0 || nx >= width || ny >= map.height() || !map.cellAt(nx, ny).walkable()) {
                    continue;
                }
                int neighborWorldId = ny * width + nx;
                int neighborCompact = denseIndex[neighborWorldId];
                int reached = boundedFlood(map, denseIndex, worldIdByCompact, width, worldId, neighborCompact, visited, touched);
                for (int t : touched) {
                    visited[t] = false;
                }
                touched.clear();
                if (reached >= ESCAPE_BRANCH_MIN_CELLS) {
                    branches++;
                }
            }
            result[c] = branches;
        }
        return result;
    }

    /** Bounded BFS from {@code startCompact}, never revisiting {@code excludeWorldId}
     *  (the observer's own cell), up to {@link #ESCAPE_FLOOD_RADIUS} steps. Returns
     *  the number of distinct cells visited (including the start). */
    private static int boundedFlood(GridMap map, int[] denseIndex, int[] worldIdByCompact, int width, int excludeWorldId,
            int startCompact, boolean[] visited, List<Integer> touched) {
        record Node(int compact, int depth) {
        }
        ArrayDeque<Node> queue = new ArrayDeque<>();
        visited[startCompact] = true;
        touched.add(startCompact);
        queue.add(new Node(startCompact, 0));
        int count = 0;
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            count++;
            if (node.depth() >= ESCAPE_FLOOD_RADIUS) {
                continue;
            }
            int worldId = worldIdByCompact[node.compact()];
            GridPosition pos = new GridPosition(worldId % width, worldId / width);
            for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, pos)) {
                int neighborWorldId = neighbor.position().y() * width + neighbor.position().x();
                if (neighborWorldId == excludeWorldId) {
                    continue;
                }
                int neighborCompact = denseIndex[neighborWorldId];
                if (neighborCompact >= 0 && !visited[neighborCompact]) {
                    visited[neighborCompact] = true;
                    touched.add(neighborCompact);
                    queue.add(new Node(neighborCompact, node.depth() + 1));
                }
            }
        }
        return count;
    }

    private static void computeApproaches(GridMap map, int[] denseIndex, int[] worldIdByCompact, int width,
            int height, List<SightBlocker> blockers, int[] approachAnchor, double[] approachRange,
            boolean[] approachBoundary) {
        int cellCount = worldIdByCompact.length;
        for (int c = 0; c < cellCount; c++) {
            int worldId = worldIdByCompact[c];
            int ox = worldId % width;
            int oy = worldId / width;
            GridPosition origin = new GridPosition(ox, oy);
            int base = c * APPROACH_SECTORS;
            for (int sector = 0; sector < APPROACH_SECTORS; sector++) {
                int[][] ray = STENCIL[sector];
                int lastAnchor = -1;
                double lastRange = 0;
                boolean boundary = false;
                for (int[] offset : ray) {
                    int tx = ox + offset[0];
                    int ty = oy + offset[1];
                    if (tx < 0 || ty < 0 || tx >= width || ty >= height || !map.cellAt(tx, ty).walkable()) {
                        boundary = lastAnchor >= 0;
                        break;
                    }
                    GridPosition target = new GridPosition(tx, ty);
                    if (!LineOfSight.isVisible(origin, target, blockers)) {
                        boundary = lastAnchor >= 0;
                        break;
                    }
                    lastAnchor = ty * width + tx;
                    lastRange = Math.sqrt((double) offset[0] * offset[0] + (double) offset[1] * offset[1]);
                }
                if (lastAnchor >= 0) {
                    approachAnchor[base + sector] = lastAnchor;
                    approachRange[base + sector] = lastRange;
                    approachBoundary[base + sector] = boundary;
                }
            }
        }
    }

    private static int[][][] buildStencil() {
        int[][][] stencil = new int[APPROACH_SECTORS][][];
        for (int sector = 0; sector < APPROACH_SECTORS; sector++) {
            double angle = 2.0 * Math.PI * sector / APPROACH_SECTORS;
            double cos = StrictMath.cos(angle);
            double sin = StrictMath.sin(angle);
            List<int[]> offsets = new ArrayList<>();
            int lastDx = Integer.MIN_VALUE;
            int lastDy = Integer.MIN_VALUE;
            for (int r = 1; r <= APPROACH_MAX_RANGE_CELLS; r++) {
                int dx = (int) Math.round(cos * r);
                int dy = (int) Math.round(sin * r);
                if (dx == 0 && dy == 0) {
                    continue;
                }
                if (dx == lastDx && dy == lastDy) {
                    continue;
                }
                offsets.add(new int[]{dx, dy});
                lastDx = dx;
                lastDy = dy;
            }
            stencil[sector] = offsets.toArray(new int[0][]);
        }
        return stencil;
    }
}
