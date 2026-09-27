package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * Immutable snapshot of one currently active smoke thrown by the observing player's own
 * team (spatial design "Review clarifications": own/team utility announcements may
 * expose their planned/observed cells and timing). A team's own smoke is known to that
 * team deterministically the instant it exists — no observation credit is involved,
 * unlike enemy utility, which is never exposed through this record.
 *
 * @param throwId         the round-local physical throw identity (same numbering as
 *                        {@link UtilityProgress#id()})
 * @param thrower         the teammate (or the observer) who threw it
 * @param center          the cell the cloud is centered on
 * @param radiusCells     the cloud's sight-blocking radius, in cells (positive, finite)
 * @param activeTicksLeft remaining active ticks from the snapshot tick (positive)
 */
public record TeamSmoke(int throwId, PlayerId thrower, GridPosition center, double radiusCells, int activeTicksLeft) {

    /**
     * Validates the snapshot.
     *
     * @throws NullPointerException     if {@code thrower} or {@code center} is null
     * @throws IllegalArgumentException if {@code radiusCells} is not positive and finite,
     *                                  or {@code activeTicksLeft} is not positive
     */
    public TeamSmoke {
        Objects.requireNonNull(thrower, "thrower");
        Objects.requireNonNull(center, "center");
        if (!(radiusCells > 0) || !Double.isFinite(radiusCells)) {
            throw new IllegalArgumentException("radiusCells must be positive and finite");
        }
        if (activeTicksLeft <= 0) {
            throw new IllegalArgumentException("activeTicksLeft must be positive");
        }
    }

    /**
     * Returns whether this smoke covers {@code cell}, using the same Euclidean
     * cell-distance test the physical cloud uses for sight blocking.
     *
     * @param cell the cell to check
     * @return {@code true} if {@code cell} is within {@link #radiusCells} of {@link #center}
     */
    public boolean covers(GridPosition cell) {
        double dx = cell.x() - center.x();
        double dy = cell.y() - center.y();
        return Math.sqrt(dx * dx + dy * dy) <= radiusCells;
    }
}
