package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Position;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

/**
 * Who can hear a sound (roadmap E2): a breadth-first flood over walkable cells from the
 * sound's source, out to a loudness-specific radius in cells. Deliberately not the
 * existing {@code LineOfSight} raycast — that answers "can A see B" for one pair on a
 * straight line, while sound needs "everyone within N cells of walkable travel" — and
 * deliberately not a Euclidean-distance radius either, which would let sound cross
 * straight through a wall. Reuses {@code Pathfinder}'s 8-directional,
 * corner-cutting-safe neighbor rule (duplicated here rather than shared, since
 * {@code Pathfinder}'s copy is a private implementation detail of A* with no equivalent
 * public hook): sound travels the same connected space a player would have to walk, so a
 * diagonal step past a wall's corner shouldn't leak through here any more than movement
 * can there.
 *
 * <p>Stateless and uncached on purpose. A fresh flood per event is cheap enough here
 * because callers only invoke this for genuinely rare events (a zone transition, a
 * resolved duel, a bomb plant) — never once per tick per mover — so there's no
 * precomputed zone-adjacency table to maintain or invalidate. Pure function of the map
 * and positions passed in: no RNG, trivially deterministic (roadmap 1.1).
 */
public final class SoundPropagation {

    // Same order and corner-cutting rule as Pathfinder.DIRECTIONS. Not shared: this is
    // an unweighted reachability flood with no path cost or heuristic, a genuinely
    // different traversal from A*.
    private static final int[][] DIRECTIONS = {
            {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}
    };

    private SoundPropagation() {
    }

    /**
     * Finds which of the given listeners are within {@code radiusCells} of walkable
     * travel from {@code source} — the audience for one sound event.
     *
     * @param map         the map the sound travels across
     * @param source      the sound's origin, in game units
     * @param radiusCells how far the sound carries, in cells of walkable travel
     * @param listeners   candidate listeners to test
     * @return the subset of {@code listeners} within earshot, in their original order
     * @throws IndexOutOfBoundsException if {@code source} is outside the map
     */
    public static List<Player> audibleFrom(GridMap map, Position source, int radiusCells, List<Player> listeners) {
        GridPosition origin = map.gridPositionOf(source);
        boolean[][] reached = flood(map, origin, radiusCells);

        List<Player> audible = new ArrayList<>();
        for (Player listener : listeners) {
            GridPosition at = map.gridPositionOf(listener.mover().position());
            if (reached[at.y()][at.x()]) {
                audible.add(listener);
            }
        }
        return audible;
    }

    private static boolean[][] flood(GridMap map, GridPosition origin, int radiusCells) {
        boolean[][] reached = new boolean[map.height()][map.width()];
        int[][] hops = new int[map.height()][map.width()];
        for (int[] row : hops) {
            Arrays.fill(row, -1);
        }

        Queue<GridPosition> frontier = new ArrayDeque<>();
        reached[origin.y()][origin.x()] = true;
        hops[origin.y()][origin.x()] = 0;
        frontier.add(origin);

        while (!frontier.isEmpty()) {
            GridPosition current = frontier.poll();
            int hop = hops[current.y()][current.x()];
            if (hop >= radiusCells) {
                continue;
            }
            for (int[] direction : DIRECTIONS) {
                int nx = current.x() + direction[0];
                int ny = current.y() + direction[1];
                if (nx < 0 || nx >= map.width() || ny < 0 || ny >= map.height()) {
                    continue;
                }
                if (reached[ny][nx] || !map.cellAt(nx, ny).walkable()) {
                    continue;
                }
                boolean diagonal = direction[0] != 0 && direction[1] != 0;
                if (diagonal && !canCutCorner(map, current.x(), current.y(), direction)) {
                    continue;
                }
                reached[ny][nx] = true;
                hops[ny][nx] = hop + 1;
                frontier.add(new GridPosition(nx, ny));
            }
        }
        return reached;
    }

    private static boolean canCutCorner(GridMap map, int x, int y, int[] direction) {
        boolean horizontalOpen = map.cellAt(x + direction[0], y).walkable();
        boolean verticalOpen = map.cellAt(x, y + direction[1]).walkable();
        return horizontalOpen && verticalOpen;
    }
}
