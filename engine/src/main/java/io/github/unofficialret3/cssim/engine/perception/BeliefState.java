package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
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
     * The decay half-life, in ticks, at {@code gameSense == 100} — confidence decays
     * fastest (most correctly) here. Roadmap E4: {@code GameSense} governs decay speed,
     * not memory duration — a sharp player recognizes stale information as stale and
     * discounts it quickly; a low-{@code GameSense} player keeps trusting old reads too
     * long and gets baited by them (see {@link #MAX_HALF_LIFE_TICKS}).
     */
    public static final double MIN_HALF_LIFE_TICKS = 50; // 5s at TICK_MS=100, gameSense=100

    /**
     * The decay half-life, in ticks, at {@code gameSense == 0} — confidence decays
     * slowest here, so a stale belief keeps granting high expectation for far longer
     * than it should.
     */
    public static final double MAX_HALF_LIFE_TICKS = 200; // 20s at TICK_MS=100, gameSense=0

    /** Confirmed deaths outlive positional reports until this round state is discarded. */
    private final Set<PlayerId> knownDead = new LinkedHashSet<>();

    private final Map<PlayerId, EnemyBelief> beliefs = new LinkedHashMap<>();

    private final Map<Integer, EnemyUtilityBelief> utilityBeliefs = new LinkedHashMap<>();
    /** Records only an observation delivered through a permitted perception path.
     * @param observation direct utility observation
     * @throws NullPointerException for null observation
     */
    public void observeUtility(EnemyUtilityBelief observation) {
        Objects.requireNonNull(observation); utilityBeliefs.putIfAbsent(observation.observationId(), observation);
    }
    /** Returns immutable dated utility observations; absence means unknown.
     * @return observations in first-observed order
     */
    public List<EnemyUtilityBelief> utilityBeliefs() { return List.copyOf(utilityBeliefs.values()); }

    /** Creates an empty knowledge store for one player in a fresh round. */
    public BeliefState() { }

    /**
     * Records a positional observation unless this enemy is confirmed dead. Confirmed
     * deaths take precedence over every source, including reports arriving after death.
     * Other observations replace the previous positional belief.
     *
     * @param belief the new belief to record
     * @throws NullPointerException if {@code belief} is null
     */
    public void update(EnemyBelief belief) {
        Objects.requireNonNull(belief, "belief");
        if (!knownDead.contains(belief.enemyId())) beliefs.put(belief.enemyId(), belief);
    }

    /**
     * Removes an enemy's position and prevents subsequent reports from restoring it.
     * Repeated notifications are harmless; a fresh round creates a fresh belief state.
     * @param enemyId player confirmed dead by public death information
     * @throws NullPointerException if enemyId is null
     */
    public void recordConfirmedDeath(PlayerId enemyId) {
        Objects.requireNonNull(enemyId, "enemyId");
        knownDead.add(enemyId);
        beliefs.remove(enemyId);
    }

    /**
     * Returns the current belief about one enemy, if any has ever been recorded.
     * Confidence is returned exactly as stored — not decayed; see
     * {@link #expectationOf} for the decayed reading.
     *
     * @param enemyId the enemy to look up
     * @return the belief, or empty if unknown or confirmed dead
     * @throws NullPointerException if {@code enemyId} is null
     */
    public Optional<EnemyBelief> beliefAbout(PlayerId enemyId) {
        Objects.requireNonNull(enemyId, "enemyId");
        return Optional.ofNullable(beliefs.get(enemyId));
    }

    /**
     * Returns every enemy belief currently tracked, in insertion order — the
     * read-only accessor a restricted view (roadmap I, P6) exposes to a designated
     * IGL, as opposed to {@link #beliefAbout}'s single-enemy lookup.
     *
     * @return every currently-tracked {@link EnemyBelief}, defensively copied
     */
    public List<EnemyBelief> allBeliefs() {
        return List.copyOf(beliefs.values());
    }

    /**
     * How much this player should expect contact with one specific enemy, right now, in
     * the given zone — {@code Combatant.expectation()}'s input (roadmap C3/1.6).
     * {@link #NO_INFORMATION_EXPECTATION} unless a belief about that exact enemy exists
     * and was recorded in that exact zone — a belief about the right enemy in the
     * <em>wrong</em> zone is still a positional surprise ("I knew he was on A, not
     * here"). Otherwise scales with the belief's confidence after exponential decay
     * (roadmap E4), floored at {@link #NO_INFORMATION_EXPECTATION} so even a
     * heavily-decayed match counts for something over no information at all. No hard
     * staleness cutoff exists anymore — decay alone asymptotically approaches the floor
     * (see {@link #decayedConfidence}), which is what replaced E1/E2's original
     * {@code STALE_AFTER_TICKS} placeholder.
     *
     * @param enemyId     the enemy contact is happening with
     * @param contactZone the zone the contact is actually happening in
     * @param now         the current tick
     * @param gameSense   the querying player's {@code GameSense}, {@code [0, 100]} —
     *                    see {@link #decayedConfidence}
     * @return zero for a confirmed death; otherwise expectation in {@code [NO_INFORMATION_EXPECTATION, 1]}
     * @throws NullPointerException if {@code enemyId} or {@code contactZone} is null
     */
    public double expectationOf(PlayerId enemyId, ZoneId contactZone, int now, double gameSense) {
        Objects.requireNonNull(enemyId, "enemyId");
        Objects.requireNonNull(contactZone, "contactZone");
        if (knownDead.contains(enemyId)) return 0.0;
        EnemyBelief belief = beliefs.get(enemyId);
        if (belief == null || !belief.lastKnownZone().equals(contactZone)) {
            return NO_INFORMATION_EXPECTATION;
        }
        double decayed = decayedConfidence(belief, now, gameSense);
        return NO_INFORMATION_EXPECTATION + (1 - NO_INFORMATION_EXPECTATION) * decayed;
    }

    /**
     * Applies exponential decay to a belief's stored confidence based on how long ago
     * it was recorded (roadmap E4). The half-life shrinks from
     * {@link #MAX_HALF_LIFE_TICKS} at {@code gameSense == 0} to
     * {@link #MIN_HALF_LIFE_TICKS} at {@code gameSense == 100} — see this class's
     * {@link #MIN_HALF_LIFE_TICKS} doc for why higher {@code GameSense} means <em>faster</em>
     * decay, not slower.
     *
     * @param belief    the belief to decay
     * @param now       the current tick; if not after {@code belief}'s own tick, no
     *                  decay has happened yet and the stored confidence is returned as-is
     * @param gameSense the querying player's {@code GameSense}, {@code [0, 100]}
     * @return the decayed confidence, in {@code [0, 1]}
     * @throws NullPointerException if {@code belief} is null
     */
    public static double decayedConfidence(EnemyBelief belief, int now, double gameSense) {
        Objects.requireNonNull(belief, "belief");
        int elapsed = now - belief.lastUpdatedTick();
        if (elapsed <= 0) {
            return belief.confidence();
        }
        double halfLife = MAX_HALF_LIFE_TICKS - (MAX_HALF_LIFE_TICKS - MIN_HALF_LIFE_TICKS) * (gameSense / 100.0);
        return belief.confidence() * StrictMath.pow(0.5, elapsed / halfLife);
    }

    /**
     * The confidence-weighted number of {@code aliveEnemies} this belief state has no
     * usable read on right now — roadmap 1.7's own inference example ("3 enemies seen
     * on A, so at most 2 elsewhere"), expressed as a continuous expected count rather
     * than a hard integer: a fresh, full-confidence sighting removes very nearly one
     * enemy from the "could still be anywhere" pool, while a stale or low-confidence
     * read only partially does, so weak inputs correctly produce a softer estimate
     * instead of a false-precise headcount.
     *
     * <p><strong>Not wired into {@link #expectationOf} or anything else yet.</strong>
     * This is deliberately inert groundwork for Block F: knowing "at most ~1 enemy is
     * realistically still out there" is what would let an aggressive peek for an
     * isolated 1v1 be a reasoned decision instead of a guess, but making that call is
     * F1's Action-Set/utility-scoring job, not a belief-state concern — F1 doesn't
     * exist yet ({@code PlaceholderAi} has no peek/aggression decision at all). Wiring
     * this into {@code expectationOf} now, before anything can consume it for an actual
     * decision, would mean guessing at an effect size with no real behavior to calibrate
     * against — exactly the kind of premature tuning Block E's own "S — ohne Ausnahme"
     * scoping exists to avoid. F1/F-block should call this directly once it has a
     * decision to feed it into.
     *
     * @param aliveEnemies candidate living enemies; confirmed deaths are excluded even from stale lists
     * @param now          the current tick
     * @param gameSense    the querying player's {@code GameSense}, {@code [0, 100]} —
     *                      gates decay the same way {@link #expectationOf} uses it, so a
     *                      sharp player's count reflects reality faster than a dull
     *                      player's does
     * @return the expected number of {@code aliveEnemies} with no fresh, confident,
     *         tracked belief right now — never negative
     * @throws NullPointerException if {@code aliveEnemies} is null
     */
    public double stillUnaccounted(List<PlayerId> aliveEnemies, int now, double gameSense) {
        Objects.requireNonNull(aliveEnemies, "aliveEnemies");
        double accounted = 0;
        int possible = 0;
        for (PlayerId enemy : aliveEnemies) {
            if (knownDead.contains(enemy)) continue;
            possible++;
            EnemyBelief belief = beliefs.get(enemy);
            if (belief != null) {
                accounted += decayedConfidence(belief, now, gameSense);
            }
        }
        return Math.max(0, possible - accounted);
    }
}
