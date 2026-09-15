package io.github.unofficialret3.cssim.engine.utility;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

/**
 * Shared, unsourced placeholder for how long any thrown grenade takes to travel from
 * thrower to target (roadmap Block H) — a pure time delay, not a simulated trajectory:
 * no arc, no collision, no miss chance. Every grenade type (smoke, flash, and later
 * molotov/HE/decoy) always lands exactly on its target cell after this delay, and all
 * of them share one placeholder speed rather than each inventing its own unsourced
 * number for what is, physically, the same kind of throw. Public: {@code
 * engine.core.RoundSimulator} needs this directly for grenade types (like the
 * flashbang) that don't need a whole {@code SightBlocker}-shaped class of their own.
 */
public final class GrenadeFlight {

    /** Placeholder straight-line flight speed, in cells per tick (~640 units/s). */
    public static final double FLIGHT_SPEED_CELLS_PER_TICK = 2.0;

    private GrenadeFlight() {
    }

    /**
     * Returns the flight time from {@code origin} to {@code target}, in ticks: distance
     * divided by {@link #FLIGHT_SPEED_CELLS_PER_TICK}, rounded up, minimum one tick —
     * even a throw at one's own feet isn't instant.
     *
     * @param origin the thrower's cell at the moment of the throw
     * @param target the cell the grenade lands on
     * @return the flight time, in ticks, at least 1
     */
    public static int ticksBetween(GridPosition origin, GridPosition target) {
        double dx = target.x() - origin.x();
        double dy = target.y() - origin.y();
        double distance = Math.sqrt(dx * dx + dy * dy);
        return Math.max(1, (int) Math.ceil(distance / FLIGHT_SPEED_CELLS_PER_TICK));
    }
}
