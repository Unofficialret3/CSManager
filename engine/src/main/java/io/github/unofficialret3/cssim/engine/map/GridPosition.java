package io.github.unofficialret3.cssim.engine.map;

/**
 * A cell coordinate within a {@link GridMap}'s grid — grid units, not game units (see
 * {@link GridMap#cellSize()} for that conversion).
 *
 * @param x the column, {@code 0 <= x < GridMap.width()}
 * @param y the row, {@code 0 <= y < GridMap.height()}
 */
public record GridPosition(int x, int y) {
}
