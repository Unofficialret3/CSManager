package io.github.unofficialret3.cssim.engine.map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A loaded map: a grid of {@link Cell}s plus its identity and scale (roadmap 1.5).
 * Immutable once loaded — package-private constructor, built only by
 * {@link GridMapLoader}.
 */
public final class GridMap {

    private final MapId mapId;
    private final int cellSize;
    private final int width;
    private final int height;
    private final Cell[][] cells;
    private final Map<ZoneId, List<ZoneId>> zoneAdjacency;
    private final Map<ZoneId, List<GridPosition>> derivedZones;

    /**
     * Package-private: only {@link GridMapLoader} constructs a {@code GridMap}, so every
     * instance has already passed the format's validation.
     *
     * @param mapId    this map's identifier
     * @param cellSize the size of one cell, in game units
     * @param width    the grid's width, in cells
     * @param height   the grid's height, in cells
     * @param cells    the grid's cells, indexed {@code [y][x]}; not copied, caller must
     *                 not retain a mutable reference to it
     */
    GridMap(MapId mapId, int cellSize, int width, int height, Cell[][] cells) {
        this(mapId, cellSize, width, height, cells, computeZoneAdjacency(width, height, cells), Collections.emptyMap());
    }

    /**
     * Private constructor used by {@link #withDerivedZones(Map)}.
     */
    private GridMap(MapId mapId, int cellSize, int width, int height, Cell[][] cells,
            Map<ZoneId, List<ZoneId>> zoneAdjacency, Map<ZoneId, List<GridPosition>> derivedZones) {
        this.mapId = mapId;
        this.cellSize = cellSize;
        this.width = width;
        this.height = height;
        this.cells = cells;
        this.zoneAdjacency = zoneAdjacency;
        this.derivedZones = derivedZones;
    }

    /**
     * Scans every cell once, recording two zones as adjacent whenever an east or south
     * 4-directional step crosses from one non-null zone into a different non-null zone
     * — checking only those two directions (not all four) still finds every bordering
     * pair exactly once, since a cell's west/north neighbor already recorded the same
     * edge from its own east/south step. Computed once here, at load time, rather than
     * lazily: bundled maps are small enough that eager computation costs nothing, and it
     * avoids any lazy-init/cache-invalidation complexity for an immutable map that never
     * changes after loading.
     */
    private static Map<ZoneId, List<ZoneId>> computeZoneAdjacency(int width, int height, Cell[][] cells) {
        Map<ZoneId, LinkedHashSet<ZoneId>> adjacency = new LinkedHashMap<>();
        int[][] deltas = {{1, 0}, {0, 1}};
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                ZoneId zone = cells[y][x].zoneId();
                if (zone == null) {
                    continue;
                }
                for (int[] delta : deltas) {
                    int nx = x + delta[0];
                    int ny = y + delta[1];
                    if (nx >= width || ny >= height) {
                        continue;
                    }
                    ZoneId neighborZone = cells[ny][nx].zoneId();
                    if (neighborZone == null || neighborZone.equals(zone)) {
                        continue;
                    }
                    adjacency.computeIfAbsent(zone, unused -> new LinkedHashSet<>()).add(neighborZone);
                    adjacency.computeIfAbsent(neighborZone, unused -> new LinkedHashSet<>()).add(zone);
                }
            }
        }
        Map<ZoneId, List<ZoneId>> result = new LinkedHashMap<>();
        for (Map.Entry<ZoneId, LinkedHashSet<ZoneId>> entry : adjacency.entrySet()) {
            result.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return result;
    }

    /**
     * Returns this map's identifier.
     *
     * @return the map's {@link MapId}
     */
    public MapId mapId() {
        return mapId;
    }

    /**
     * Returns the size of one cell.
     *
     * @return the cell size, in game units (roadmap 1.5: ~32)
     */
    public int cellSize() {
        return cellSize;
    }

    /**
     * Returns the grid's width.
     *
     * @return the width, in cells
     */
    public int width() {
        return width;
    }

    /**
     * Returns the grid's height.
     *
     * @return the height, in cells
     */
    public int height() {
        return height;
    }

    /**
     * Returns the cell at the given grid coordinates.
     *
     * @param x the column, {@code 0 <= x < width()}
     * @param y the row, {@code 0 <= y < height()}
     * @return the cell at {@code (x, y)}
     * @throws IndexOutOfBoundsException if {@code x} or {@code y} is outside the grid
     */
    public Cell cellAt(int x, int y) {
        checkBounds(x, y);
        return cells[y][x];
    }

    /**
     * Returns every authored (not derived) walkable cell belonging to a named zone, in
     * row-major order — internal helper used as the fallback path for
     * {@link #walkableCellsInZone(ZoneId)}.
     *
     * @param zoneId the zone to search for
     * @return immutable list of matching walkable cells; empty if the zone has no walkable
     *         cells, or no cell on this map belongs to it at all
     */
    private List<GridPosition> walkableCellsInZoneAuthoredOnly(ZoneId zoneId) {
        List<GridPosition> matches = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Cell cell = cellAt(x, y);
                if (cell.walkable() && zoneId.equals(cell.zoneId())) {
                    matches.add(new GridPosition(x, y));
                }
            }
        }
        return List.copyOf(matches);
    }

    /**
     * Returns whether any cell on this map (walkable or not) belongs to a named authored
     * zone — internal helper used for collision detection in {@link
     * #withDerivedZones(Map)}.
     *
     * @param zoneId the zone to search for
     * @return true if any cell has this zone id; false otherwise
     */
    private boolean hasAuthoredZoneId(ZoneId zoneId) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (zoneId.equals(cellAt(x, y).zoneId())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Returns every walkable cell belonging to a named zone, in row-major order — the
     * single source of truth for "is this map's spawn/site geometry usable at all"
     * ({@code batch.Scenario}'s own validation, and the map editor's completeness check,
     * both call this rather than each re-implementing the same scan). For derived zones
     * registered via {@link #withDerivedZones(Map)}, returns the registered cells; for
     * authored zones, scans the cell grid.
     *
     * @param zoneId the zone to search for
     * @return matching walkable cells; empty if the zone has no walkable cells, or no
     *         cell on this map belongs to it at all
     * @throws NullPointerException if {@code zoneId} is null
     */
    public List<GridPosition> walkableCellsInZone(ZoneId zoneId) {
        Objects.requireNonNull(zoneId, "zoneId");
        List<GridPosition> derived = derivedZones.get(zoneId);
        if (derived != null) {
            return derived;
        }
        return walkableCellsInZoneAuthoredOnly(zoneId);
    }

    /**
     * Returns a zone's representative point: the unweighted average of its walkable
     * cells' centers (roadmap E5, and reused by F1's knowledge-based facing) — the point
     * a consumer draws a belief marker at, or turns to face, since a belief only ever
     * names a zone, never an exact position. For the rectangular zones every bundled map
     * currently uses, this average lands back inside a cell belonging to the same zone
     * (an oddly-shaped or disconnected zone isn't guaranteed to); nothing here currently
     * produces such a zone, so a real centroid/nearest-interior-cell fix is deferred
     * until one does.
     *
     * @param zoneId the zone to find the center of
     * @return the average position of {@link #walkableCellsInZone(ZoneId)}'s cells
     * @throws NullPointerException     if {@code zoneId} is null
     * @throws IllegalArgumentException if the zone has no walkable cells on this map
     */
    public Position zoneCenter(ZoneId zoneId) {
        List<GridPosition> cells = walkableCellsInZone(zoneId);
        if (cells.isEmpty()) {
            throw new IllegalArgumentException("zone has no walkable cells: " + zoneId);
        }
        double sumX = 0;
        double sumY = 0;
        for (GridPosition cell : cells) {
            Position center = cellCenter(cell);
            sumX += center.x();
            sumY += center.y();
        }
        return new Position(sumX / cells.size(), sumY / cells.size());
    }

    /**
     * Returns a copy of this map with additional zones resolvable through {@link
     * #walkableCellsInZone(ZoneId)}/{@link #zoneCenter(ZoneId)}, without changing any
     * cell's own authored {@link Cell#zoneId()} — used for {@code
     * engine.map.analysis}'s computed entries, staging points and control point, which
     * live outside {@code engine.map} and so need a public construction path (roadmap
     * gate 2). The original map is unmodified; this map's cells and zone adjacency are
     * shared with it.
     *
     * @param derivedZones additional zone id to walkable-cell-list mappings
     * @return a new map with both this map's authored zones and {@code derivedZones}
     *         resolvable
     * @throws NullPointerException     if {@code derivedZones}, or any key/value/list
     *                                   element within it, is null
     * @throws IllegalArgumentException if any key in {@code derivedZones} is already an
     *                                   authored zone id on this map (found on any cell),
     *                                   or already a derived zone id on this map
     */
    public GridMap withDerivedZones(Map<ZoneId, List<GridPosition>> derivedZones) {
        Objects.requireNonNull(derivedZones, "derivedZones");
        Map<ZoneId, List<GridPosition>> merged = new LinkedHashMap<>(this.derivedZones);
        for (Map.Entry<ZoneId, List<GridPosition>> entry : derivedZones.entrySet()) {
            ZoneId id = Objects.requireNonNull(entry.getKey(), "derivedZones key");
            List<GridPosition> cells = List.copyOf(Objects.requireNonNull(entry.getValue(), "derivedZones value"));
            for (GridPosition c : cells) {
                Objects.requireNonNull(c, "derivedZones cell");
            }
            if (hasAuthoredZoneId(id)) {
                throw new IllegalArgumentException("derived zone id collides with an authored zone: " + id);
            }
            if (merged.containsKey(id)) {
                throw new IllegalArgumentException("derived zone id already registered: " + id);
            }
            merged.put(id, cells);
        }
        return new GridMap(mapId, cellSize, width, height, this.cells, this.zoneAdjacency, Collections.unmodifiableMap(merged));
    }

    /**
     * Returns every derived zone registered via {@link #withDerivedZones(Map)} on this
     * map, keyed by zone ID, each value already defensively copied and immutable —
     * used by {@code engine.map.analysis}'s {@code SpatialObjectives} to enumerate the
     * effective (authored + derived) zone catalog and its replay-identity digest,
     * without inferring membership from {@link #cellAt}/{@link #zoneNeighbors}, which
     * only ever see authored zones.
     *
     * @return an immutable map from derived zone ID to its walkable cells; empty if no
     *         derived zones have been registered
     */
    public Map<ZoneId, List<GridPosition>> derivedZones() {
        return derivedZones;
    }

    /**
     * Returns every zone that borders {@code zoneId} — sharing at least one 4-directional
     * cell edge with it — in first-discovered (row-major scan) order. Roadmap F1's
     * `Peek` action is the first consumer: no other engine code tracked which zones are
     * near each other before this (see this class's own DECISIONS.md entry for why that
     * was previously and deliberately left unbuilt). Note: derived zones registered via
     * {@link #withDerivedZones(Map)} never appear in this result; zone adjacency is
     * computed only from authored cell zones.
     *
     * @param zoneId the zone to find neighbors of
     * @return bordering zones; empty if {@code zoneId} has no cells on this map, or none
     *         of its cells border a different zone
     * @throws NullPointerException if {@code zoneId} is null
     */
    public List<ZoneId> zoneNeighbors(ZoneId zoneId) {
        Objects.requireNonNull(zoneId, "zoneId");
        return zoneAdjacency.getOrDefault(zoneId, List.of());
    }

    /**
     * Converts a grid cell to its center point in continuous game units — the point a
     * {@link Mover} following a path actually travels through.
     *
     * @param position the cell to convert
     * @return the cell's center, in game units
     * @throws IndexOutOfBoundsException if {@code position} is outside the grid
     */
    public Position cellCenter(GridPosition position) {
        checkBounds(position.x(), position.y());
        return new Position((position.x() + 0.5) * cellSize, (position.y() + 0.5) * cellSize);
    }

    /**
     * Converts a continuous position to the grid cell containing it — the inverse of
     * {@link #cellCenter(GridPosition)}.
     *
     * @param position the position to convert
     * @return the cell containing {@code position}
     * @throws IndexOutOfBoundsException if the resulting cell is outside the grid
     */
    public GridPosition gridPositionOf(Position position) {
        int x = (int) (position.x() / cellSize);
        int y = (int) (position.y() / cellSize);
        checkBounds(x, y);
        return new GridPosition(x, y);
    }

    private void checkBounds(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IndexOutOfBoundsException("(" + x + ", " + y + ") is outside " + width + "x" + height);
        }
    }
}
