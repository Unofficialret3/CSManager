package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * The fastest travel time from one side's spawn to every walkable cell on a map, in
 * ticks at {@code Mover}'s standard movement speed (roadmap gate 2, §2.1) — the
 * shared building block behind entries, contact timing and mid-round eligibility.
 * {@link Double#POSITIVE_INFINITY} marks a cell unreachable from that spawn.
 *
 * @param width  the source map's width, in cells
 * @param height the source map's height, in cells
 * @param ticks  travel time in ticks, indexed {@code [y][x]}; not copied, caller
 *               must not retain a mutable reference to it
 */
public record TravelTimeField(int width, int height, double[][] ticks) {

    /**
     * Validates the field's shape.
     *
     * @throws NullPointerException     if {@code ticks} is null
     * @throws IllegalArgumentException if {@code width}/{@code height} is not
     *                                  positive, or {@code ticks}'s shape doesn't
     *                                  match {@code height}/{@code width}
     */
    public TravelTimeField {
        Objects.requireNonNull(ticks, "ticks");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width/height must be positive");
        }
        if (ticks.length != height) {
            throw new IllegalArgumentException("ticks.length must equal height");
        }
        for (double[] row : ticks) {
            if (row.length != width) {
                throw new IllegalArgumentException("every ticks row must have length width");
            }
        }
    }

    /**
     * Returns the travel time to a cell.
     *
     * @param position the cell to look up
     * @return ticks to reach {@code position}, or {@link Double#POSITIVE_INFINITY}
     *         if unreachable
     * @throws NullPointerException      if {@code position} is null
     * @throws IndexOutOfBoundsException if {@code position} is outside this field's
     *                                   bounds
     */
    public double at(GridPosition position) {
        Objects.requireNonNull(position, "position");
        if (position.x() < 0 || position.x() >= width || position.y() < 0 || position.y() >= height) {
            throw new IndexOutOfBoundsException(position + " is outside " + width + "x" + height);
        }
        return ticks[position.y()][position.x()];
    }
}
