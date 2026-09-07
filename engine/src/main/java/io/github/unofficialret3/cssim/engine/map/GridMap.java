package io.github.unofficialret3.cssim.engine.map;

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
        this.mapId = mapId;
        this.cellSize = cellSize;
        this.width = width;
        this.height = height;
        this.cells = cells;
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
