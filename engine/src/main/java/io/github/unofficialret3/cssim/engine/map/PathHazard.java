package io.github.unofficialret3.cssim.engine.map;

/**
 * A source of extra pathfinding cost — a temporary fire zone (roadmap H3) implements
 * this the same way a smoke implements {@link SightBlocker}: {@link Pathfinder} takes a
 * list of these and treats every entry identically, never special-casing any one
 * hazard type. Defined here, not in {@code engine.utility}, so {@code engine.map}
 * never has to depend on {@code engine.utility} — the dependency runs the other way,
 * same direction as {@code SightBlocker}.
 */
@FunctionalInterface
public interface PathHazard {

    /**
     * Returns the extra cost of stepping onto {@code cell} right now, on top of the
     * normal orthogonal/diagonal move cost.
     *
     * @param cell the cell being considered
     * @return additional cost, {@code 0} if this hazard doesn't currently affect {@code
     *         cell} — must never be negative; {@link Pathfinder} sums every hazard's
     *         cost additively and relies on the result never reducing a step's cost
     *         below its base move cost, or its A* search stops being admissible
     */
    double extraCost(GridPosition cell);
}
