package io.github.unofficialret3.cssim.engine.map;

import java.util.List;
import java.util.Objects;

/**
 * Geometric field of view, independent of movement and awareness (roadmap B7).
 * Angles use map coordinates: zero faces east, 90 faces south (positive y).
 * There is no distance limit; obstacles are checked separately through grid LOS.
 *
 * @param facingDegrees direction of gaze, normalized to [0, 360)
 * @param fieldOfViewDegrees full cone width in (0, 360], with inclusive edges
 */
public record SightCone(double facingDegrees, double fieldOfViewDegrees) {
    /**
     * Validates the cone and normalizes its facing.
     * @param facingDegrees any finite facing angle in degrees
     * @param fieldOfViewDegrees finite full cone width in (0, 360]
     * @throws IllegalArgumentException if either angle is invalid
     */
    public SightCone {
        if (!Double.isFinite(facingDegrees) || !Double.isFinite(fieldOfViewDegrees)
                || fieldOfViewDegrees <= 0 || fieldOfViewDegrees > 360) {
            throw new IllegalArgumentException("Facing must be finite; field of view must be in (0, 360]");
        }
        facingDegrees = ((facingDegrees % 360) + 360) % 360;
    }

    /**
     * Checks the target's continuous bearing, without testing walls. Coincident
     * positions are inside every cone because they have no distinct bearing.
     * Uses StrictMath for reproducibility; a 1e-10 degree tolerance includes edges
     * despite rounding when converting a bearing from radians.
     * @param observer observer position in game units
     * @param target target position in game units
     * @return whether the target is inside the angular field of view
     * @throws NullPointerException if either position is null
     * @throws IllegalArgumentException if coordinates or their differences are non-finite
     */
    public boolean contains(Position observer, Position target) {
        requireFinite(observer);
        requireFinite(target);
        double dx = target.x() - observer.x();
        double dy = target.y() - observer.y();
        if (!Double.isFinite(dx) || !Double.isFinite(dy)) {
            throw new IllegalArgumentException("Position difference must be finite");
        }
        if (dx == 0 && dy == 0) return true;
        double bearing = StrictMath.toDegrees(StrictMath.atan2(dy, dx));
        double difference = StrictMath.abs(StrictMath.IEEEremainder(bearing - facingDegrees, 360));
        return difference <= fieldOfViewDegrees / 2 + 1e-10;
    }

    /**
     * Checks the angular cone and then the existing grid raycast. The caller supplies
     * all static and dynamic blockers; this method adds no perception or surprise state.
     * @param map map defining cell size and position bounds
     * @param observer observer position in game units
     * @param target target position in game units
     * @param blockers static and dynamic sight blockers, with no null entries
     * @return whether the target is inside the cone and has unobstructed grid LOS
     * @throws NullPointerException if any argument or blocker is null
     * @throws IllegalArgumentException if a position is non-finite or outside the map
     */
    public boolean isVisible(GridMap map, Position observer, Position target, List<SightBlocker> blockers) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(blockers, "blockers");
        for (SightBlocker blocker : blockers) Objects.requireNonNull(blocker, "blocker");
        requireInMap(map, observer);
        requireInMap(map, target);
        return contains(observer, target) && LineOfSight.isVisible(cell(map, observer), cell(map, target), blockers);
    }

    private static void requireFinite(Position position) {
        Objects.requireNonNull(position, "position");
        if (!Double.isFinite(position.x()) || !Double.isFinite(position.y())) {
            throw new IllegalArgumentException("Position coordinates must be finite");
        }
    }

    private static void requireInMap(GridMap map, Position position) {
        requireFinite(position);
        if (position.x() < 0 || position.y() < 0
                || position.x() >= (double) map.width() * map.cellSize()
                || position.y() >= (double) map.height() * map.cellSize()) {
            throw new IllegalArgumentException("Position is outside the map");
        }
    }

    private static GridPosition cell(GridMap map, Position position) {
        return new GridPosition((int) (position.x() / map.cellSize()), (int) (position.y() / map.cellSize()));
    }
}
