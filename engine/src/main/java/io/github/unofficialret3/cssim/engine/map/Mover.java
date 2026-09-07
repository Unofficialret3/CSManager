package io.github.unofficialret3.cssim.engine.map;

import io.github.unofficialret3.cssim.engine.core.Engine;

import java.util.List;

/**
 * An entity moving through a {@link GridMap} at a fixed speed, following a path —
 * typically one produced by {@link Pathfinder} (roadmap B4).
 *
 * Collision with the map is handled entirely by following the path faithfully: movement
 * always travels cell-center to cell-center, one path segment at a time, never in a
 * straight line toward a later waypoint. Since {@link Pathfinder} already guarantees
 * every consecutive pair of cells in a path is walkable and free of corner-cutting, a
 * mover that never deviates from that sequence can't clip through a wall — no separate
 * collision check is needed here. Player-vs-player collision doesn't exist yet; there
 * are no simultaneous real players to collide with before Block C.
 */
public final class Mover {

    private final GridMap map;
    private final double speedUnitsPerSecond;
    private Position position;
    private List<GridPosition> path = List.of();
    private int nextWaypointIndex = 0;

    /**
     * Creates a mover at a starting position, with no path to follow yet.
     *
     * @param map                 the map this mover moves on
     * @param startPosition       the mover's initial position
     * @param speedUnitsPerSecond the mover's speed, in game units per second
     */
    public Mover(GridMap map, Position startPosition, double speedUnitsPerSecond) {
        this.map = map;
        this.position = startPosition;
        this.speedUnitsPerSecond = speedUnitsPerSecond;
    }

    /**
     * Returns the mover's current position.
     *
     * @return the current position
     */
    public Position position() {
        return position;
    }

    /**
     * Returns whether the mover still has path waypoints left to reach.
     *
     * @return {@code true} if there are unreached waypoints
     */
    public boolean isMoving() {
        return nextWaypointIndex < path.size();
    }

    /**
     * Replaces the path this mover follows, resetting progress to its first waypoint.
     * Expected to already be validated (e.g. by {@link Pathfinder}) — not re-validated
     * here. If the first waypoint is the mover's current cell (as
     * {@link Pathfinder#findPath} returns), it is consumed for free on the next
     * {@link #advanceOneTick()} rather than costing movement budget.
     *
     * @param newPath the waypoints to follow, in order
     */
    public void followPath(List<GridPosition> newPath) {
        this.path = newPath;
        this.nextWaypointIndex = 0;
    }

    /**
     * Advances the mover by one tick's worth of movement ({@link Engine#TICK_MS}),
     * following the current path one waypoint at a time — cascading through several
     * waypoints in a single tick if speed allows, and stopping exactly at the final
     * waypoint without overshooting. Does nothing if {@link #isMoving()} is
     * {@code false}.
     */
    public void advanceOneTick() {
        double remainingDistance = speedUnitsPerSecond * Engine.TICK_MS / 1000.0;

        while (remainingDistance > 0 && isMoving()) {
            Position target = map.cellCenter(path.get(nextWaypointIndex));
            double dx = target.x() - position.x();
            double dy = target.y() - position.y();
            double distanceToTarget = Math.hypot(dx, dy);

            if (distanceToTarget <= remainingDistance) {
                position = target;
                remainingDistance -= distanceToTarget;
                nextWaypointIndex++;
            } else {
                double t = remainingDistance / distanceToTarget;
                position = new Position(position.x() + dx * t, position.y() + dy * t);
                remainingDistance = 0;
            }
        }
    }
}
