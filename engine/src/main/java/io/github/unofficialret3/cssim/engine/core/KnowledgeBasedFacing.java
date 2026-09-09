package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link RoundDriver} decorator (roadmap F1, staged) that replaces a wrapped driver's
 * movement-direction-only facing with a turn-rate-limited, knowledge-based one: look at
 * an active combat target, else look toward the most recent worthwhile belief about an
 * enemy, else fall back to the wrapped driver's own facing. This is what makes a player
 * turn around when shot at from outside their cone, and what makes a stationary
 * {@code HOLD} player's gaze track a threat instead of staying frozen forever (the gap
 * {@code CombatLab}'s own Javadoc calls out deliberately).
 *
 * <p>Needs the {@link RoundSimulator} that owns this round to read combat status and
 * belief state — but {@code RoundSimulator}'s constructor needs a fully-built
 * {@link RoundDriver} first. Resolved by two-phase construction: build this driver with
 * just the movement driver and the roster, construct the {@code RoundSimulator} with it,
 * then call {@link #attachSimulator(RoundSimulator)} once before the first tick. Calling
 * {@link #facingDegrees} or {@link #advanceOneTick} before attaching falls back to the
 * wrapped driver's facing untouched — enough to not crash, not meant to be relied on.
 */
public final class KnowledgeBasedFacing implements RoundDriver {

    /**
     * Turn speed, in degrees per second. Placeholder, unsourced — a 180° turn takes
     * about half a second. The turn-rate cap is this class's only new time cost; a
     * separate "notice the threat" reaction delay is deliberately not modeled as a
     * second latency (see this class's DECISIONS.md entry).
     */
    static final double TURN_DEGREES_PER_SECOND = 360.0;

    private final RoundDriver wrapped;
    private final GridMap map;
    private final List<Player> players;
    private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
    private RoundSimulator simulator;

    /**
     * Wraps a movement driver with knowledge-based facing.
     *
     * @param wrapped the movement policy to wrap; its own {@code advanceOneTick} is
     *                delegated to unchanged, and its facing is used until the target/
     *                belief priority below has something better to offer
     * @param map     the map being played, for turning toward a believed zone's center
     * @param players every player in the round, in any order
     */
    public KnowledgeBasedFacing(RoundDriver wrapped, GridMap map, List<Player> players) {
        this.wrapped = wrapped;
        this.map = map;
        this.players = players;
        for (Player player : players) {
            facing.put(player.id(), 0.0);
        }
    }

    /**
     * Completes this driver's two-phase construction: supplies the {@link RoundSimulator}
     * that owns this round, so {@link #advanceOneTick} can read combat status and belief
     * state from it. Must be called exactly once, after the simulator is constructed with
     * this driver and before the first {@code advanceOneTick} call. Calling
     * {@link #advanceOneTick} beforehand is not an error — facing just falls back to the
     * wrapped driver's own until this is called.
     *
     * @param simulator the round's simulator
     * @throws NullPointerException if {@code simulator} is null
     */
    public void attachSimulator(RoundSimulator simulator) {
        this.simulator = Objects.requireNonNull(simulator, "simulator");
    }

    /**
     * {@inheritDoc}
     * @param playerId the player to look up
     * @return this player's current turn-rate-limited facing, in degrees
     */
    @Override
    public double facingDegrees(PlayerId playerId) {
        return facing.get(playerId);
    }

    /**
     * Advances movement through the wrapped driver, then updates every living player's
     * facing one turn-rate-limited step toward its current desired direction (active
     * target, else a recent belief, else the wrapped driver's own facing).
     *
     * @param round the round to act within
     */
    @Override
    public void advanceOneTick(RoundState round) {
        wrapped.advanceOneTick(round);
        for (Player player : players) {
            if (!player.alive()) {
                continue;
            }
            double desired = desiredFacing(player);
            double maxStep = TURN_DEGREES_PER_SECOND * Engine.TICK_MS / 1000.0;
            facing.put(player.id(), turnToward(facing.get(player.id()), desired, maxStep));
        }
    }

    private double desiredFacing(Player player) {
        if (simulator == null) {
            return wrapped.facingDegrees(player.id());
        }
        CombatStatus status = simulator.combatStatusOf(player.id());
        if (status.target() != null) {
            Player target = playerById(status.target());
            return bearing(player.mover().position(), target.mover().position());
        }
        Optional<EnemyBelief> recent = mostRecentWorthwhileBelief(player);
        if (recent.isPresent()) {
            Position zoneCenter = map.zoneCenter(recent.get().lastKnownZone());
            return bearing(player.mover().position(), zoneCenter);
        }
        return wrapped.facingDegrees(player.id());
    }

    private Optional<EnemyBelief> mostRecentWorthwhileBelief(Player player) {
        BeliefState beliefs = simulator.beliefStateOf(player.id());
        int now = simulator.currentTick();
        EnemyBelief best = null;
        for (Player candidate : players) {
            if (candidate.side() == player.side()) {
                continue;
            }
            EnemyBelief belief = beliefs.beliefAbout(candidate.id()).orElse(null);
            if (belief == null) {
                continue;
            }
            if (now - belief.lastUpdatedTick() > BeliefState.MIN_HALF_LIFE_TICKS) {
                continue;
            }
            if (best == null || belief.lastUpdatedTick() > best.lastUpdatedTick()) {
                best = belief;
            }
        }
        return Optional.ofNullable(best);
    }

    private Player playerById(PlayerId id) {
        for (Player player : players) {
            if (player.id().equals(id)) {
                return player;
            }
        }
        throw new IllegalArgumentException("unknown player " + id);
    }

    private static double bearing(Position from, Position to) {
        return Math.toDegrees(Math.atan2(to.y() - from.y(), to.x() - from.x()));
    }

    /** Turns {@code current} toward {@code desired} by at most {@code maxStep} degrees, via the shorter arc. */
    private static double turnToward(double current, double desired, double maxStep) {
        double diff = normalize(desired - current);
        double step = Math.max(-maxStep, Math.min(maxStep, diff));
        return normalize(current + step);
    }

    /** Normalizes an angle to {@code (-180, 180]}. */
    private static double normalize(double degrees) {
        double result = degrees % 360.0;
        if (result <= -180.0) result += 360.0;
        if (result > 180.0) result -= 360.0;
        return result;
    }
}
