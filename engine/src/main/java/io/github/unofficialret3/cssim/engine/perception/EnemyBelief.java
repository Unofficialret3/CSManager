package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * One player's belief about a single enemy's whereabouts (roadmap 1.7) — the belief
 * state's atomic unit. Immutable; a new observation replaces the old entry outright
 * rather than mutating it (see {@link BeliefState#update(EnemyBelief)}).
 *
 * @param enemyId         the enemy this belief is about
 * @param lastKnownZone   the zone the enemy was believed to occupy as of
 *                        {@code lastUpdatedTick} — never exact position; even a
 *                        {@link InfoSource#SIGHT} belief is recorded at zone
 *                        granularity, since that's what {@link BeliefState#expectationOf}
 *                        matches against
 * @param lastUpdatedTick the tick this belief was recorded
 * @param confidence      how strongly this belief is held, {@code [0, 1]}
 * @param source          where this belief came from
 */
public record EnemyBelief(PlayerId enemyId, ZoneId lastKnownZone, int lastUpdatedTick, double confidence, InfoSource source) {

    /**
     * Validates this belief.
     *
     * @throws NullPointerException     if {@code enemyId}, {@code lastKnownZone}, or
     *                                  {@code source} is null
     * @throws IllegalArgumentException if {@code lastUpdatedTick} is negative, or
     *                                  {@code confidence} is outside {@code [0, 1]}
     */
    public EnemyBelief {
        Objects.requireNonNull(enemyId, "enemyId");
        Objects.requireNonNull(lastKnownZone, "lastKnownZone");
        Objects.requireNonNull(source, "source");
        if (lastUpdatedTick < 0) {
            throw new IllegalArgumentException("lastUpdatedTick must be nonnegative, was " + lastUpdatedTick);
        }
        if (!Double.isFinite(confidence) || confidence < 0 || confidence > 1) {
            throw new IllegalArgumentException("confidence must be in [0, 1], was " + confidence);
        }
    }
}
