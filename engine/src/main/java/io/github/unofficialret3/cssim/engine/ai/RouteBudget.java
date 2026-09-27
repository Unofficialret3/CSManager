package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;

import java.util.List;
import java.util.Optional;

/**
 * The aggregate detailed-route budget of one player's spatial review (roadmap §2.1
 * review clarification: "One spatial review owns at most four A* calls TOTAL across
 * destination and route selection (a direct and a risk-aware query each count) ...
 * reserve the fourth query for that fallback when needed").
 *
 * <p>{@link TacticalAi} opens one budget per player per tick and routes <em>every</em>
 * {@link Pathfinder#findPath} call it makes for that player through {@link #findPath}
 * — destination finalists, the objective-deadline travel check, dedicated objective
 * interaction paths and between-review re-paths alike — so the bound is enforced at a
 * single choke point rather than asserted in prose. Destination selection may use only
 * {@link #remainingForSelection()} queries, leaving {@link #FALLBACK_RESERVE} for the
 * component-aware fallback. Task 4's risk-aware route policy shares this same counter.
 *
 * <p>Package-private: a per-tick, per-player implementation detail of {@link
 * TacticalAi}; its counters surface read-only through {@code SpatialSnapshot.Review}.
 */
final class RouteBudget {

    /** Maximum detailed route queries per spatial review, fallback included. */
    static final int MAX_ROUTE_QUERIES = 4;
    /** Queries destination selection must leave unused for the reachable fallback. */
    static final int FALLBACK_RESERVE = 1;

    private int used;
    private int refused;

    /**
     * Runs one A* query if the budget still allows it.
     *
     * @param map   the map to search
     * @param start the start cell
     * @param goal  the goal cell
     * @return the path, or empty if the budget is exhausted or no path exists
     */
    Optional<List<GridPosition>> findPath(GridMap map, GridPosition start, GridPosition goal) {
        if (used >= MAX_ROUTE_QUERIES) {
            refused++;
            return Optional.empty();
        }
        used++;
        return Pathfinder.findPath(map, start, goal);
    }

    /** @return how many A* queries this budget has already run */
    int used() {
        return used;
    }

    /** @return how many queries were refused because the budget was exhausted */
    int refused() {
        return refused;
    }

    /** @return queries still available, fallback reserve included */
    int remaining() {
        return MAX_ROUTE_QUERIES - used;
    }

    /** @return queries destination selection may still spend without touching the
     *          reserved fallback query */
    int remainingForSelection() {
        return Math.max(0, remaining() - FALLBACK_RESERVE);
    }
}
