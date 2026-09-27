package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.PathHazard;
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
 * {@link Pathfinder#findPath} call it makes for that player through {@link #query}
 * — destination finalists, the objective-deadline travel check, dedicated objective
 * interaction paths, between-review re-paths and {@link RoutePolicy}'s direct and
 * risk-aware corridor queries alike — so the bound is enforced at a single choke point
 * rather than asserted in prose. Destination selection may use only {@link
 * #remainingForSelection()} queries, leaving {@link #FALLBACK_RESERVE} for the
 * component-aware fallback; when that fallback is not needed the reserved query is
 * what Task 4's risk-aware corridor query spends. There is no second counter.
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
     * The outcome of one budgeted query, keeping "the budget refused to search" apart
     * from "the search ran and found no route" (Task 3 review finding: conflating the
     * two could suppress an objective-deadline decision).
     *
     * @param path    the path found, empty when refused or when no route exists
     * @param refused whether the query was refused because the budget was exhausted
     *                (then no search ran and {@code path} is empty)
     */
    record Result(Optional<List<GridPosition>> path, boolean refused) {
    }

    /**
     * Runs one plain (direct, time-only) A* query if the budget still allows it.
     *
     * @param map   the map to search
     * @param start the start cell
     * @param goal  the goal cell
     * @return the path, or empty if the budget is exhausted or no path exists
     */
    Optional<List<GridPosition>> findPath(GridMap map, GridPosition start, GridPosition goal) {
        return query(map, start, goal, List.of()).path();
    }

    /**
     * Runs one A* query — plain when {@code hazards} is empty, otherwise with those
     * nonnegative extra cell costs on top of the move cost — if the budget still allows
     * it. Both kinds count identically against the same aggregate budget.
     *
     * @param map     the map to search
     * @param start   the start cell
     * @param goal    the goal cell
     * @param hazards extra-cost terms for {@link Pathfinder#findPath(GridMap, GridPosition,
     *                GridPosition, List)}; empty for a direct query
     * @return the result, distinguishing a refusal from a genuine absence of route
     */
    Result query(GridMap map, GridPosition start, GridPosition goal, List<PathHazard> hazards) {
        if (used >= MAX_ROUTE_QUERIES) {
            refused++;
            return new Result(Optional.empty(), true);
        }
        used++;
        return new Result(Pathfinder.findPath(map, start, goal, hazards), false);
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
