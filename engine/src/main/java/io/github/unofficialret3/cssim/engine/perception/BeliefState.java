package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One player's beliefs about every enemy they've perceived so far this round (roadmap
 * 1.7). Backed by a {@code LinkedHashMap}, not a {@code HashMap} — CLAUDE.md's
 * determinism rules forbid hash-ordered collections in decision-relevant code.
 * Iteration order isn't read by anything today, but keeping it stable (insertion order)
 * costs nothing and rules out a class of future determinism bugs if it ever is.
 */
public final class BeliefState {

    /**
     * Expectation returned when there's no usable belief about a specific contact — an
     * ambush. Not zero: a player is never assumed to have literally zero situational
     * awareness, only no information about this particular enemy right now.
     */
    public static final double NO_INFORMATION_EXPECTATION = 0.1;

    /**
     * How long a belief stays usable for computing expectation, in ticks, before it's
     * treated as if it never existed. A placeholder for Block E4's real confidence-decay
     * curve — a hard cutoff instead of a smooth falloff, so a single early sighting can't
     * grant permanent full expectation for the rest of the round.
     */
    public static final int STALE_AFTER_TICKS = 100; // 10 real-time seconds at TICK_MS=100

    private final Map<PlayerId, EnemyBelief> beliefs = new LinkedHashMap<>();

    /**
     * Records a new observation, replacing whatever belief this player held about that
     * enemy before. Every caller in {@code engine.perception} only calls this with a
     * belief it just directly observed, so a newer call is always at least as current as
     * whatever it replaces — no precedence rule between sources is needed.
     *
     * @param belief the new belief to record
     * @throws NullPointerException if {@code belief} is null
     */
    public void update(EnemyBelief belief) {
        Objects.requireNonNull(belief, "belief");
        beliefs.put(belief.enemyId(), belief);
    }

    /**
     * Returns the current belief about one enemy, if any has ever been recorded.
     *
     * @param enemyId the enemy to look up
     * @return the belief, or empty if none has been recorded yet
     * @throws NullPointerException if {@code enemyId} is null
     */
    public Optional<EnemyBelief> beliefAbout(PlayerId enemyId) {
        Objects.requireNonNull(enemyId, "enemyId");
        return Optional.ofNullable(beliefs.get(enemyId));
    }

    /**
     * How much this player should expect contact with one specific enemy, right now, in
     * the given zone — {@code Combatant.expectation()}'s input (roadmap C3/1.6).
     * {@link #NO_INFORMATION_EXPECTATION} unless a belief about that exact enemy exists,
     * was recorded in that exact zone, and is no older than {@link #STALE_AFTER_TICKS} —
     * a belief about the right enemy in the <em>wrong</em> zone is still a positional
     * surprise ("I knew he was on A, not here"). Otherwise scales linearly with the
     * belief's stored confidence, floored at {@link #NO_INFORMATION_EXPECTATION} so even
     * a low-confidence match counts for something over no information at all.
     *
     * @param enemyId     the enemy contact is happening with
     * @param contactZone the zone the contact is actually happening in
     * @param now         the current tick
     * @return expectation in {@code [NO_INFORMATION_EXPECTATION, 1]}
     * @throws NullPointerException if {@code enemyId} or {@code contactZone} is null
     */
    public double expectationOf(PlayerId enemyId, ZoneId contactZone, int now) {
        Objects.requireNonNull(enemyId, "enemyId");
        Objects.requireNonNull(contactZone, "contactZone");
        EnemyBelief belief = beliefs.get(enemyId);
        if (belief == null
                || !belief.lastKnownZone().equals(contactZone)
                || now - belief.lastUpdatedTick() > STALE_AFTER_TICKS) {
            return NO_INFORMATION_EXPECTATION;
        }
        return NO_INFORMATION_EXPECTATION + (1 - NO_INFORMATION_EXPECTATION) * belief.confidence();
    }
}
