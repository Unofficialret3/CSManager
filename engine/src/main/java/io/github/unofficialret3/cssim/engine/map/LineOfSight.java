package io.github.unofficialret3.cssim.engine.map;

import java.util.ArrayList;
import java.util.List;

/**
 * Line-of-sight raycasting over a {@link GridMap} (roadmap B5): cheap enough for
 * 10,000-match batch runs, and deliberately not a precomputed visibility matrix — every
 * query walks the cells between two points live, against whichever {@link SightBlocker}s
 * are passed in, so a temporary occluder blocks sight for exactly as many ticks as it
 * exists, with nothing to invalidate when it stops.
 *
 * 2D simplification (roadmap 1.5): height is ignored entirely. A crouching player behind
 * a low wall and a standing player at the same (x, y) are equally visible or invisible.
 */
public final class LineOfSight {

    private LineOfSight() {
    }

    /**
     * Returns whether {@code to} is visible from {@code from}.
     *
     * The ray follows Bresenham's line algorithm between the two cells. A diagonal step
     * is blocked if either of its two flanking orthogonal cells blocks sight — the same
     * corner-cutting rule {@link Pathfinder} applies to movement, so a sightline can't
     * slip through a gap a player couldn't walk through either. Neither endpoint is ever
     * treated as blocking its own check — a player standing in cover can still see, and
     * be seen at, their own cell.
     *
     * @param from     the observer's cell
     * @param to       the target's cell
     * @param blockers every sight blocker to consult — typically a
     *                 {@link StaticSightBlocker} for the map plus any active dynamic
     *                 occluders
     * @return {@code true} if no blocker occludes the line between them
     */
    public static boolean isVisible(GridPosition from, GridPosition to, List<SightBlocker> blockers) {
        List<GridPosition> line = bresenhamLine(from, to);

        for (int i = 1; i < line.size(); i++) {
            GridPosition previous = line.get(i - 1);
            GridPosition cell = line.get(i);

            if (!cell.equals(to) && isBlockedByAny(cell, blockers)) {
                return false;
            }

            int dx = cell.x() - previous.x();
            int dy = cell.y() - previous.y();
            if (dx != 0 && dy != 0) {
                GridPosition flank1 = new GridPosition(previous.x() + dx, previous.y());
                GridPosition flank2 = new GridPosition(previous.x(), previous.y() + dy);
                if (isBlockedByAny(flank1, blockers) || isBlockedByAny(flank2, blockers)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isBlockedByAny(GridPosition cell, List<SightBlocker> blockers) {
        for (SightBlocker blocker : blockers) {
            if (blocker.isBlocked(cell)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns every grid cell the line from {@code from} to {@code to} passes through,
     * in order, via Bresenham's line algorithm — both endpoints included. Integer-only,
     * so it's exactly reproducible on every platform (roadmap 1.1).
     *
     * @param from the line's start cell
     * @param to   the line's end cell
     * @return the cells the line crosses, from {@code from} to {@code to} inclusive
     */
    static List<GridPosition> bresenhamLine(GridPosition from, GridPosition to) {
        List<GridPosition> cells = new ArrayList<>();

        int x0 = from.x();
        int y0 = from.y();
        int x1 = to.x();
        int y1 = to.y();

        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int error = dx + dy;

        int x = x0;
        int y = y0;
        while (true) {
            cells.add(new GridPosition(x, y));
            if (x == x1 && y == y1) {
                break;
            }
            int e2 = 2 * error;
            if (e2 >= dy) {
                error += dy;
                x += sx;
            }
            if (e2 <= dx) {
                error += dx;
                y += sy;
            }
        }
        return cells;
    }
}
