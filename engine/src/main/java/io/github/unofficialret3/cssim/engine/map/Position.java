package io.github.unofficialret3.cssim.engine.map;

/**
 * A continuous position in game units — not grid cells (see {@link GridPosition} for
 * that, and {@link GridMap#cellCenter(GridPosition)} to convert between them).
 *
 * @param x the x coordinate, in game units
 * @param y the y coordinate, in game units
 */
public record Position(double x, double y) {
}
