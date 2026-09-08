package io.github.unofficialret3.cssim.tools.mapeditor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The map editor's in-memory, mutable mirror of a B1 map JSON file (roadmap J6): a
 * {@code cells} character grid painted from a {@link CellType} legend, a parallel
 * {@code zones} character grid painted from a {@link ZoneType} legend, plus undo/redo
 * over paint strokes and resizes. Deliberately its own model rather than wrapping
 * {@code engine.map.GridMap} — that type is immutable and, once loaded, has already
 * thrown away the original legend characters, which the editor needs to keep (so
 * re-saving after a small edit doesn't reassign every character and produce a
 * pointless diff). {@link MapDocumentIo} converts between this and the actual file
 * format, validating every save through the real {@code engine.map.GridMapLoader} so
 * the editor can never write a file the engine itself would reject.
 *
 * <p>Undo/redo covers paint strokes and resizes only, not identity fields
 * ({@link #mapId()}, {@link #cellSize()}) or palette edits — those are rare,
 * deliberate actions a user is unlikely to want to "accidentally" undo along with a
 * brush stroke.
 */
public final class MapDocument {

    /** Candidate characters offered to new palette entries, in preference order. */
    private static final String SYMBOL_POOL =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@$%^&*+=<>?/|~";

    private static final int MAX_UNDO_DEPTH = 200;

    private String mapId;
    private int cellSize;
    private int width;
    private int height;
    private char[][] cellGrid;
    private char[][] zoneGrid;
    private final LinkedHashMap<Character, CellType> cellTypes = new LinkedHashMap<>();
    private final LinkedHashMap<Character, ZoneType> zoneTypes = new LinkedHashMap<>();
    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private final Deque<Snapshot> redoStack = new ArrayDeque<>();

    /**
     * Creates a blank map: every cell {@link CellType#DEFAULT_OPEN}, every cell outside
     * any zone ({@link ZoneType#NONE}), starting palette exactly the B1 convention
     * ({@code .}/{@code #}/{@code o}).
     *
     * @param mapId    this map's identifier
     * @param cellSize the size of one cell, in game units
     * @param width    the grid's width, in cells
     * @param height   the grid's height, in cells
     * @throws NullPointerException     if {@code mapId} is null
     * @throws IllegalArgumentException if {@code mapId} is blank, or {@code cellSize},
     *                                  {@code width}, or {@code height} is not positive
     */
    public MapDocument(String mapId, int cellSize, int width, int height) {
        this.mapId = requireBlankFree(mapId, "mapId");
        this.cellSize = requirePositive(cellSize, "cellSize");
        this.width = requirePositive(width, "width");
        this.height = requirePositive(height, "height");
        cellTypes.put(CellType.DEFAULT_OPEN.symbol(), CellType.DEFAULT_OPEN);
        cellTypes.put(CellType.DEFAULT_WALL.symbol(), CellType.DEFAULT_WALL);
        cellTypes.put(CellType.DEFAULT_COVER.symbol(), CellType.DEFAULT_COVER);
        zoneTypes.put(ZoneType.NONE.symbol(), ZoneType.NONE);
        // Pre-seeded, not left for the author to type: batch.Scenario rejects a map
        // outright without exactly these four zone names, so seeding them removes the
        // one typo ("Tspawn", "ASite", ...) that would otherwise only surface much
        // later, at batch-run time instead of while still drawing the map.
        zoneTypes.put(ZoneType.T_SPAWN.symbol(), ZoneType.T_SPAWN);
        zoneTypes.put(ZoneType.CT_SPAWN.symbol(), ZoneType.CT_SPAWN);
        zoneTypes.put(ZoneType.A_SITE.symbol(), ZoneType.A_SITE);
        zoneTypes.put(ZoneType.B_SITE.symbol(), ZoneType.B_SITE);
        cellGrid = filled(width, height, CellType.DEFAULT_OPEN.symbol());
        zoneGrid = filled(width, height, ZoneType.NONE.symbol());
    }

    /**
     * Package-private restore constructor: only {@link MapDocumentIo} builds a document
     * with an arbitrary, already-validated palette and grid loaded from a file, so every
     * other document always starts from the clean default palette above.
     *
     * @param mapId     this map's identifier
     * @param cellSize  the size of one cell, in game units
     * @param cellTypes the loaded cell legend, in file order
     * @param zoneTypes the loaded zone legend, in file order
     * @param cellGrid  the loaded cell grid, indexed {@code [y][x]}; not copied
     * @param zoneGrid  the loaded zone grid, indexed {@code [y][x]}; not copied
     */
    MapDocument(
            String mapId, int cellSize,
            LinkedHashMap<Character, CellType> cellTypes, LinkedHashMap<Character, ZoneType> zoneTypes,
            char[][] cellGrid, char[][] zoneGrid) {
        this.mapId = mapId;
        this.cellSize = cellSize;
        this.height = cellGrid.length;
        this.width = cellGrid[0].length;
        this.cellTypes.putAll(cellTypes);
        this.zoneTypes.putAll(zoneTypes);
        this.cellGrid = cellGrid;
        this.zoneGrid = zoneGrid;
    }

    /** @return this map's identifier */
    public String mapId() {
        return mapId;
    }

    /**
     * Renames this map. Not covered by undo/redo (see the class doc).
     *
     * @param mapId the new identifier
     * @throws NullPointerException     if {@code mapId} is null
     * @throws IllegalArgumentException if {@code mapId} is blank
     */
    public void setMapId(String mapId) {
        this.mapId = requireBlankFree(mapId, "mapId");
    }

    /** @return the size of one cell, in game units */
    public int cellSize() {
        return cellSize;
    }

    /**
     * Changes the cell size. Not covered by undo/redo (see the class doc).
     *
     * @param cellSize the new cell size, in game units
     * @throws IllegalArgumentException if {@code cellSize} is not positive
     */
    public void setCellSize(int cellSize) {
        this.cellSize = requirePositive(cellSize, "cellSize");
    }

    /** @return the grid's width, in cells */
    public int width() {
        return width;
    }

    /** @return the grid's height, in cells */
    public int height() {
        return height;
    }

    /**
     * Returns the legend character painted at a cell.
     *
     * @param x the column, {@code 0 <= x < width()}
     * @param y the row, {@code 0 <= y < height()}
     * @return the {@link CellType#symbol()} painted there
     * @throws IndexOutOfBoundsException if {@code x} or {@code y} is outside the grid
     */
    public char cellAt(int x, int y) {
        checkBounds(x, y);
        return cellGrid[y][x];
    }

    /**
     * Returns the zoneLegend character painted at a cell.
     *
     * @param x the column, {@code 0 <= x < width()}
     * @param y the row, {@code 0 <= y < height()}
     * @return the {@link ZoneType#symbol()} painted there
     * @throws IndexOutOfBoundsException if {@code x} or {@code y} is outside the grid
     */
    public char zoneAt(int x, int y) {
        checkBounds(x, y);
        return zoneGrid[y][x];
    }

    /** @return every cell type in this map's legend, in the order they were added */
    public List<CellType> cellTypes() {
        return List.copyOf(cellTypes.values());
    }

    /** @return every zone type in this map's zoneLegend, in the order they were added */
    public List<ZoneType> zoneTypes() {
        return List.copyOf(zoneTypes.values());
    }

    /**
     * Looks up a cell type by its legend character.
     *
     * @param symbol the legend character
     * @return the matching {@link CellType}
     * @throws IllegalArgumentException if no cell type uses that character
     */
    public CellType cellType(char symbol) {
        CellType type = cellTypes.get(symbol);
        if (type == null) {
            throw new IllegalArgumentException("unknown cell type: '" + symbol + "'");
        }
        return type;
    }

    /**
     * Looks up a zone type by its zoneLegend character.
     *
     * @param symbol the zoneLegend character
     * @return the matching {@link ZoneType}
     * @throws IllegalArgumentException if no zone type uses that character
     */
    public ZoneType zoneType(char symbol) {
        ZoneType type = zoneTypes.get(symbol);
        if (type == null) {
            throw new IllegalArgumentException("unknown zone type: '" + symbol + "'");
        }
        return type;
    }

    /**
     * Adds a new cell type, auto-assigning the next unused legend character.
     *
     * @param name        a human-readable label
     * @param walkable    whether the new type is walkable
     * @param blocksSight whether the new type blocks sight
     * @param cover       whether the new type is cover
     * @return the character assigned to the new type
     * @throws IllegalStateException if every candidate character is already in use
     */
    public char addCellType(String name, boolean walkable, boolean blocksSight, boolean cover) {
        char symbol = nextFreeSymbol(cellTypes.keySet());
        cellTypes.put(symbol, new CellType(symbol, name, walkable, blocksSight, cover));
        return symbol;
    }

    /**
     * Adds a new zone type, auto-assigning the next unused zoneLegend character.
     *
     * @param zoneName the zone's name
     * @return the character assigned to the new type
     * @throws IllegalStateException if every candidate character is already in use
     */
    public char addZoneType(String zoneName) {
        char symbol = nextFreeSymbol(zoneTypes.keySet());
        zoneTypes.put(symbol, new ZoneType(symbol, zoneName));
        return symbol;
    }

    /**
     * Removes a cell type from the palette.
     *
     * @param symbol the legend character to remove
     * @throws IllegalArgumentException if that character isn't a known cell type
     * @throws IllegalStateException    if that character is still painted anywhere, or
     *                                  it's the only remaining cell type
     */
    public void removeCellType(char symbol) {
        cellType(symbol); // validates it exists
        if (cellTypes.size() <= 1) {
            throw new IllegalStateException("cannot remove the only remaining cell type");
        }
        if (isCellSymbolInUse(symbol)) {
            throw new IllegalStateException("'" + symbol + "' is still painted on the grid — repaint those cells first");
        }
        cellTypes.remove(symbol);
    }

    /**
     * Removes a zone type from the palette.
     *
     * @param symbol the zoneLegend character to remove
     * @throws IllegalArgumentException if that character isn't a known zone type
     * @throws IllegalStateException    if that character is still painted anywhere, or
     *                                  it's the only remaining zone type
     */
    public void removeZoneType(char symbol) {
        zoneType(symbol); // validates it exists
        if (zoneTypes.size() <= 1) {
            throw new IllegalStateException("cannot remove the only remaining zone type");
        }
        if (isZoneSymbolInUse(symbol)) {
            throw new IllegalStateException("'" + symbol + "' is still painted on the grid — repaint those cells first");
        }
        zoneTypes.remove(symbol);
    }

    /**
     * Returns whether a cell type's character is currently painted anywhere.
     *
     * @param symbol the legend character to check
     * @return {@code true} if at least one cell is painted with it
     */
    public boolean isCellSymbolInUse(char symbol) {
        return anyMatches(cellGrid, symbol);
    }

    /**
     * Returns whether a zone type's character is currently painted anywhere.
     *
     * @param symbol the zoneLegend character to check
     * @return {@code true} if at least one cell is painted with it
     */
    public boolean isZoneSymbolInUse(char symbol) {
        return anyMatches(zoneGrid, symbol);
    }

    /**
     * Records the current grid state as an undo point. Callers wrap a whole paint
     * stroke (mouse press to release) in exactly one {@code beginStroke()} — calling it
     * once per stroke, not once per cell, keeps undo granularity at "one drag", not
     * "one pixel".
     */
    public void beginStroke() {
        pushUndo();
    }

    /**
     * Paints one cell's legend character. Must be preceded by {@link #beginStroke()} in
     * the same stroke to be undoable.
     *
     * @param x      the column, {@code 0 <= x < width()}
     * @param y      the row, {@code 0 <= y < height()}
     * @param symbol a known {@link CellType#symbol()}
     * @throws IndexOutOfBoundsException if {@code x} or {@code y} is outside the grid
     * @throws IllegalArgumentException  if {@code symbol} isn't a known cell type
     */
    public void paintCell(int x, int y, char symbol) {
        checkBounds(x, y);
        cellType(symbol); // validates it exists
        cellGrid[y][x] = symbol;
    }

    /**
     * Paints one cell's zoneLegend character. Must be preceded by {@link #beginStroke()}
     * in the same stroke to be undoable.
     *
     * @param x      the column, {@code 0 <= x < width()}
     * @param y      the row, {@code 0 <= y < height()}
     * @param symbol a known {@link ZoneType#symbol()}
     * @throws IndexOutOfBoundsException if {@code x} or {@code y} is outside the grid
     * @throws IllegalArgumentException  if {@code symbol} isn't a known zone type
     */
    public void paintZone(int x, int y, char symbol) {
        checkBounds(x, y);
        zoneType(symbol); // validates it exists
        zoneGrid[y][x] = symbol;
    }

    /**
     * Paints every cell in a rectangle's legend character, clamped to the grid — the
     * rectangle-fill tool. One atomic undo step; do not wrap this in
     * {@link #beginStroke()} yourself.
     *
     * @param x0     one corner's column
     * @param y0     one corner's row
     * @param x1     the opposite corner's column
     * @param y1     the opposite corner's row
     * @param symbol a known {@link CellType#symbol()}
     * @throws IllegalArgumentException if {@code symbol} isn't a known cell type
     */
    public void fillCellRect(int x0, int y0, int x1, int y1, char symbol) {
        cellType(symbol); // validates it exists
        beginStroke();
        forEachClamped(x0, y0, x1, y1, (x, y) -> cellGrid[y][x] = symbol);
    }

    /**
     * Paints every cell in a rectangle's zoneLegend character, clamped to the grid — the
     * rectangle-fill tool. One atomic undo step; do not wrap this in
     * {@link #beginStroke()} yourself.
     *
     * @param x0     one corner's column
     * @param y0     one corner's row
     * @param x1     the opposite corner's column
     * @param y1     the opposite corner's row
     * @param symbol a known {@link ZoneType#symbol()}
     * @throws IllegalArgumentException if {@code symbol} isn't a known zone type
     */
    public void fillZoneRect(int x0, int y0, int x1, int y1, char symbol) {
        zoneType(symbol); // validates it exists
        beginStroke();
        forEachClamped(x0, y0, x1, y1, (x, y) -> zoneGrid[y][x] = symbol);
    }

    /**
     * Changes the grid's dimensions, anchoring existing content at the top-left and
     * filling any newly exposed area with the given symbols. One atomic undo step.
     *
     * @param newWidth        the new width, in cells
     * @param newHeight       the new height, in cells
     * @param fillCellSymbol  a known {@link CellType#symbol()} for newly exposed cells
     * @param fillZoneSymbol  a known {@link ZoneType#symbol()} for newly exposed cells
     * @throws IllegalArgumentException if {@code newWidth}/{@code newHeight} isn't
     *                                  positive, or either fill symbol is unknown
     */
    public void resize(int newWidth, int newHeight, char fillCellSymbol, char fillZoneSymbol) {
        requirePositive(newWidth, "newWidth");
        requirePositive(newHeight, "newHeight");
        cellType(fillCellSymbol); // validates it exists
        zoneType(fillZoneSymbol); // validates it exists
        beginStroke();
        char[][] newCells = filled(newWidth, newHeight, fillCellSymbol);
        char[][] newZones = filled(newWidth, newHeight, fillZoneSymbol);
        int copyWidth = Math.min(width, newWidth);
        int copyHeight = Math.min(height, newHeight);
        for (int y = 0; y < copyHeight; y++) {
            System.arraycopy(cellGrid[y], 0, newCells[y], 0, copyWidth);
            System.arraycopy(zoneGrid[y], 0, newZones[y], 0, copyWidth);
        }
        width = newWidth;
        height = newHeight;
        cellGrid = newCells;
        zoneGrid = newZones;
    }

    /**
     * Reverts to the state before the most recent {@link #beginStroke()},
     * {@link #fillCellRect}, {@link #fillZoneRect}, or {@link #resize}.
     *
     * @return {@code true} if there was a change to undo
     */
    public boolean undo() {
        Snapshot previous = undoStack.pollFirst();
        if (previous == null) {
            return false;
        }
        redoStack.push(snapshot());
        restore(previous);
        return true;
    }

    /**
     * Reapplies the most recently undone change.
     *
     * @return {@code true} if there was a change to redo
     */
    public boolean redo() {
        Snapshot next = redoStack.poll();
        if (next == null) {
            return false;
        }
        undoStack.push(snapshot());
        restore(next);
        return true;
    }

    /** @return {@code true} if {@link #undo()} would revert anything right now */
    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    /** @return {@code true} if {@link #redo()} would reapply anything right now */
    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    /**
     * Package-private raw grid access for {@link MapDocumentIo} to serialize without
     * copying every cell through the public per-cell accessors.
     *
     * @return the live cell grid, indexed {@code [y][x]} — callers must not mutate it
     */
    char[][] rawCellGrid() {
        return cellGrid;
    }

    /**
     * Package-private raw grid access for {@link MapDocumentIo}, same reasoning as
     * {@link #rawCellGrid()}.
     *
     * @return the live zone grid, indexed {@code [y][x]} — callers must not mutate it
     */
    char[][] rawZoneGrid() {
        return zoneGrid;
    }

    private void pushUndo() {
        if (undoStack.size() >= MAX_UNDO_DEPTH) {
            undoStack.removeLast();
        }
        undoStack.push(snapshot());
        redoStack.clear();
    }

    private Snapshot snapshot() {
        return new Snapshot(width, height, copyOf(cellGrid), copyOf(zoneGrid));
    }

    private void restore(Snapshot snapshot) {
        width = snapshot.width();
        height = snapshot.height();
        cellGrid = snapshot.cellGrid();
        zoneGrid = snapshot.zoneGrid();
    }

    private char nextFreeSymbol(Set<Character> taken) {
        for (int i = 0; i < SYMBOL_POOL.length(); i++) {
            char candidate = SYMBOL_POOL.charAt(i);
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("no unused legend characters remain");
    }

    private void checkBounds(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IndexOutOfBoundsException("(" + x + ", " + y + ") is outside " + width + "x" + height);
        }
    }

    private interface CellAction {
        void apply(int x, int y);
    }

    private void forEachClamped(int x0, int y0, int x1, int y1, CellAction action) {
        int fromX = Math.max(0, Math.min(x0, x1));
        int toX = Math.min(width - 1, Math.max(x0, x1));
        int fromY = Math.max(0, Math.min(y0, y1));
        int toY = Math.min(height - 1, Math.max(y0, y1));
        for (int y = fromY; y <= toY; y++) {
            for (int x = fromX; x <= toX; x++) {
                action.apply(x, y);
            }
        }
    }

    private static boolean anyMatches(char[][] grid, char symbol) {
        for (char[] row : grid) {
            for (char c : row) {
                if (c == symbol) {
                    return true;
                }
            }
        }
        return false;
    }

    private static char[][] filled(int width, int height, char symbol) {
        char[][] grid = new char[height][width];
        for (char[] row : grid) {
            java.util.Arrays.fill(row, symbol);
        }
        return grid;
    }

    private static char[][] copyOf(char[][] grid) {
        char[][] copy = new char[grid.length][];
        for (int y = 0; y < grid.length; y++) {
            copy[y] = grid[y].clone();
        }
        return copy;
    }

    private static String requireBlankFree(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    private static int requirePositive(int value, String field) {
        if (value <= 0) {
            throw new IllegalArgumentException(field + " must be positive, was " + value);
        }
        return value;
    }

    private record Snapshot(int width, int height, char[][] cellGrid, char[][] zoneGrid) {
    }
}
