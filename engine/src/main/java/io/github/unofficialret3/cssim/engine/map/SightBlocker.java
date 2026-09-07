package io.github.unofficialret3.cssim.engine.map;

/**
 * A source of sight-blocking cells — static geometry (walls, cover) and a temporary
 * dynamic occluder (a smoke, Block H) implement this exactly the same way. A
 * {@link LineOfSight} query takes a list of these and treats every entry identically;
 * it never special-cases "the map" as different from "a smoke." That uniformity is what
 * lets Block H add smokes later without changing this interface or the raycast itself
 * (roadmap 1.5, the section marked "Kritisch") — a smoke is just one more entry in the
 * list for exactly as many ticks as it's active, with nothing to invalidate when it
 * dissipates.
 */
@FunctionalInterface
public interface SightBlocker {

    /**
     * Returns whether this blocker currently occludes the given cell.
     *
     * @param cell the cell to check
     * @return {@code true} if this blocker blocks sight through {@code cell} right now
     */
    boolean isBlocked(GridPosition cell);
}
