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
        Flood flood = flood(map, origin, radiusCells);

        List<Player> audible = new ArrayList<>();
        for (Player listener : listeners) {
            GridPosition at = map.gridPositionOf(listener.mover().position());
            if (flood.reaches(at.x(), at.y())) {
                audible.add(listener);
            }
        }
        return audible;
    }

    /**
     * The flood's reachability, offset from the map's own origin — see {@link #flood}.
     * A small hearing radius on a big map has no reason to allocate (or zero-fill) a
     * full map-sized array, so the working grid only ever covers the box the flood could
     * possibly reach, clamped to the map's bounds.
     */
    private record Flood(boolean[][] reached, int minX, int minY) {
        /**
         * Whether a map cell was reached by this flood. A cell outside the working box
         * entirely (rather than inside it and simply unmarked) is reported unreached
         * too — it's provably further than the flood could ever have traveled, the same
         * conclusion the old full-map array would have stored explicitly as {@code false}.
         *
         * @param x the map-space column to check
         * @param y the map-space row to check
         * @return {@code true} if the flood's walkable path reached {@code (x, y)}
         */
        boolean reaches(int x, int y) {
            int bx = x - minX;
            int by = y - minY;
            if (bx < 0 || by < 0 || by >= reached.length || bx >= reached[0].length) {
                return false;
            }
            return reached[by][bx];
        }
    }

    private static Flood flood(GridMap map, GridPosition origin, int radiusCells) {
        // A flood can never reach further than the map itself, however large
        // radiusCells is (footsteps/gunfire use small finite radii; a bomb plant uses
        // Integer.MAX_VALUE for "the whole connected area") - clamping the box to the
        // map's own extent avoids any overflow from adding radiusCells to a coordinate.
        int reach = Math.min(radiusCells, Math.max(map.width(), map.height()));
        int minX = Math.max(0, origin.x() - reach);
        int maxX = Math.min(map.width() - 1, origin.x() + reach);
        int minY = Math.max(0, origin.y() - reach);
        int maxY = Math.min(map.height() - 1, origin.y() + reach);
        int boxWidth = maxX - minX + 1;
        int boxHeight = maxY - minY + 1;

        boolean[][] reached = new boolean[boxHeight][boxWidth];
        int[][] hops = new int[boxHeight][boxWidth];
        for (int[] row : hops) {
            Arrays.fill(row, -1);
        }

        int originX = origin.x() - minX;
        int originY = origin.y() - minY;
        Queue<GridPosition> frontier = new ArrayDeque<>();
        reached[originY][originX] = true;
        hops[originY][originX] = 0;
        frontier.add(new GridPosition(originX, originY)); // box-local coordinates from here on

        while (!frontier.isEmpty()) {
            GridPosition current = frontier.poll();
            int hop = hops[current.y()][current.x()];
            if (hop >= radiusCells) {
                continue;
            }
            for (int[] direction : DIRECTIONS) {
                int nx = current.x() + direction[0];
                int ny = current.y() + direction[1];
                if (nx < 0 || nx >= boxWidth || ny < 0 || ny >= boxHeight) {
                    continue;
                }
                int mapX = nx + minX;
                int mapY = ny + minY;
                if (reached[ny][nx] || !map.cellAt(mapX, mapY).walkable()) {
                    continue;
                }
                boolean diagonal = direction[0] != 0 && direction[1] != 0;
                if (diagonal && !canCutCorner(map, current.x() + minX, current.y() + minY, direction)) {
                    continue;
                }
                reached[ny][nx] = true;
                hops[ny][nx] = hop + 1;
                frontier.add(new GridPosition(nx, ny));
            }
        }
        return new Flood(reached, minX, minY);
    }

    private static boolean canCutCorner(GridMap map, int x, int y, int[] direction) {
        boolean horizontalOpen = map.cellAt(x + direction[0], y).walkable();
        boolean verticalOpen = map.cellAt(x, y + direction[1]).walkable();
        return horizontalOpen && verticalOpen;
    }
}
