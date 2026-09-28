package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.SightCone;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link RoundDriver} decorator (roadmap F1, staged) that replaces a wrapped driver's
 * movement-direction-only facing with a turn-rate-limited, knowledge-based one: track
 * a still-visible combat target, otherwise rank approaches derived from map geometry,
 * beliefs, tactical intent and prior teammate coverage. This is what makes a player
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
 *
 * <p><b>Hazard knowledge (roadmap §2.1-E).</b> Each tick, before ranking attention, every
 * living player's permitted {@link HazardKnowledge} is refreshed from its own team's
 * active smokes and from enemy smokes it actually observed through its prior (pre-turn)
 * facing cone and authoritative line of sight while not fully blind. Only that snapshot
 * feeds smoke <em>preference</em>; the round's live blockers still govern observation
 * credit, teammate coverage and — in {@link RoundSimulator} — every detection and combat
 * check. Fire is never a preference input (its capability gate has not passed).
 */
public final class KnowledgeBasedFacing implements RoundDriver {

    /**
     * Turn speed, in degrees per second. Placeholder, unsourced — a 180° turn takes
     * about half a second. The turn-rate cap is this class's only new time cost; a
     * separate "notice the threat" reaction delay is deliberately not modeled as a
     * second latency (see this class's DECISIONS.md entry).
     */
    static final double TURN_DEGREES_PER_SECOND = 360.0;

    /** The same 90° cone {@link RoundSimulator} uses for sight; observation of a hazard
     *  uses exactly the cone real detection uses. */
    private static final double SIGHT_FIELD_OF_VIEW_DEGREES = 90.0;

    private final RoundDriver wrapped;
    private final List<Player> players;
    private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
    private final GeometryFacingPlanner planner;
    private final GridMap map;
    private final Map<PlayerId, HazardKnowledge> knowledge = new LinkedHashMap<>();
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
        this.players = players;
        this.map = map;
        planner = new GeometryFacingPlanner(map, players);
        for (Player player : players) {
            facing.put(player.id(), 0.0);
            knowledge.put(player.id(), HazardKnowledge.NONE);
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

    /** Delegates coarse tactical intent without turning it into an authored angle. */
    @Override
    public Optional<ZoneId> attentionZone(PlayerId playerId) {
        return wrapped.attentionZone(playerId);
    }

    /** Returns the geometry-based planner's currently retained approach anchor cell,
     * without rescoring — a read-only diagnostic accessor (roadmap 2.1 §A) for {@link
     * SpatialSnapshot}. Never consulted by decision code.
     * @param playerId round player
     * @return the retained attention anchor cell, if one has been selected yet
     */
    Optional<GridPosition> attentionAnchor(PlayerId playerId) {
        return planner.attentionAnchor(playerId);
    }

    /** Returns the planner's latest attention decision as an immutable diagnostic snapshot
     * (roadmap §2.1-E), packaged from stored components without rescoring or RNG — read
     * only by {@link Engine#spatialSnapshots()}, never by decision code.
     * @param playerId round player
     * @return the latest attention decision, absent before the first geometry review
     */
    Optional<SpatialSnapshot.Attention> attentionSnapshot(PlayerId playerId) {
        return planner.attentionSnapshot(playerId);
    }

    /**
     * Returns one player's current permitted hazard-preference knowledge (roadmap §2.1-E):
     * own-team smokes and enemy smokes that player actually observed, as refreshed on the
     * latest tick. Read-only; the same immutable snapshot the facing preference used.
     *
     * @param playerId round player
     * @return the player's knowledge, {@link HazardKnowledge#NONE} before any hazard is known
     * @throws IllegalArgumentException if the player is unknown
     */
    public HazardKnowledge hazardKnowledge(PlayerId playerId) {
        HazardKnowledge known = knowledge.get(playerId);
        if (known == null) throw new IllegalArgumentException("unknown player " + playerId);
        return known;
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
        Map<PlayerId, Double> snapshot = new LinkedHashMap<>(facing);
        Map<PlayerId, Double> desired = new LinkedHashMap<>();
        List<SightBlocker> liveBlockers = simulator == null ? List.of() : simulator.liveBlockers();
        for (Player player : players) {
            if (!player.alive()) {
                continue;
            }
            if (simulator != null) {
                knowledge.put(player.id(), refreshKnowledge(player, snapshot.get(player.id()), liveBlockers));
            }
            desired.put(player.id(), desiredFacing(player, snapshot, liveBlockers));
        }
        for (Player player : players) {
            if (!player.alive()) continue;
            double maxStep = TURN_DEGREES_PER_SECOND * Engine.TICK_MS / 1000.0;
            facing.put(player.id(), turnToward(snapshot.get(player.id()), desired.get(player.id()), maxStep));
        }
    }

    private double desiredFacing(Player player, Map<PlayerId, Double> snapshot, List<SightBlocker> liveBlockers) {
        if (simulator == null) {
            return wrapped.facingDegrees(player.id());
        }
        CombatStatus status = simulator.combatStatusOf(player.id());
        if (status.target() != null && simulator.canSee(player.id(), status.target())) {
            Player target = playerById(status.target());
            return bearing(player.mover().position(), target.mover().position());
        }
        return planner.desiredFacing(player, players, simulator.beliefStateOf(player.id()),
                wrapped.attentionZone(player.id()), snapshot, simulator.currentTick(),
                wrapped.facingDegrees(player.id()), liveBlockers, knowledge.get(player.id()));
    }

    /**
     * Rebuilds one player's permitted hazard knowledge for this tick: own-team active
     * smokes are known outright; an enemy smoke is (re)confirmed only if the player is not
     * fully blind and either stands inside it or has its center inside the prior facing
     * cone with authoritative line of sight through every <em>other</em> live blocker.
     * Previously observed enemy smokes are kept until their declared retention expires,
     * or dropped early when the player now observes their center clear. No RNG.
     */
    private HazardKnowledge refreshKnowledge(Player player, double priorFacing, List<SightBlocker> liveBlockers) {
        int now = simulator.currentTick();
        HazardKnowledge previous = knowledge.get(player.id());
        List<RoundSimulator.ActiveSmoke> own = simulator.activeSmokesThrownBy(player.side());
        List<RoundSimulator.ActiveSmoke> enemy = simulator.activeSmokesThrownBy(player.side() == Side.T ? Side.CT : Side.T);
        if (own.isEmpty() && enemy.isEmpty() && previous.smokes().isEmpty()) return HazardKnowledge.NONE;
        List<HazardKnowledge.KnownSmoke> next = new ArrayList<>();
        for (RoundSimulator.ActiveSmoke active : own) {
            TeamSmoke smoke = active.snapshot();
            next.add(new HazardKnowledge.KnownSmoke(smoke.throwId(), HazardKnowledge.Source.OWN_TEAM, smoke.center(),
                    smoke.radiusCells(), since(previous, smoke.throwId(), HazardKnowledge.Source.OWN_TEAM, now), now,
                    now + smoke.activeTicksLeft()));
        }
        boolean canObserve = !player.isFullyBlind(now);
        Position origin = player.mover().position();
        GridPosition here = map.gridPositionOf(origin);
        SightCone cone = new SightCone(priorFacing, SIGHT_FIELD_OF_VIEW_DEGREES);
        List<Integer> confirmed = new ArrayList<>();
        for (RoundSimulator.ActiveSmoke active : enemy) {
            TeamSmoke smoke = active.snapshot();
            if (!canObserve) continue;
            boolean observed = smoke.covers(here) || cone.isVisible(map, origin, map.cellCenter(smoke.center()),
                    without(liveBlockers, active.cloud()));
            if (!observed) continue;
            confirmed.add(smoke.throwId());
            next.add(new HazardKnowledge.KnownSmoke(smoke.throwId(), HazardKnowledge.Source.OBSERVED, smoke.center(),
                    smoke.radiusCells(), since(previous, smoke.throwId(), HazardKnowledge.Source.OBSERVED, now), now,
                    now + HazardKnowledge.OBSERVED_SMOKE_RETENTION_TICKS));
        }
        for (HazardKnowledge.KnownSmoke old : previous.smokes()) {
            if (old.source() != HazardKnowledge.Source.OBSERVED || confirmed.contains(old.throwId())
                    || old.expiresTick() <= now) continue;
            boolean stillThere = false;
            for (RoundSimulator.ActiveSmoke active : enemy) if (active.snapshot().throwId() == old.throwId()) stillThere = true;
            // Seeing the remembered center clear (no longer inside any live cloud) is itself an observation.
            if (!stillThere && canObserve && cone.isVisible(map, origin, map.cellCenter(old.center()), liveBlockers)) continue;
            next.add(old);
        }
        next.sort(java.util.Comparator.comparing(HazardKnowledge.KnownSmoke::source)
                .thenComparingInt(HazardKnowledge.KnownSmoke::throwId));
        return next.isEmpty() ? HazardKnowledge.NONE : new HazardKnowledge(next);
    }

    /** First tick this exact smoke entered the player's knowledge through the same source. */
    private static int since(HazardKnowledge previous, int throwId, HazardKnowledge.Source source, int now) {
        for (HazardKnowledge.KnownSmoke smoke : previous.smokes())
            if (smoke.throwId() == throwId && smoke.source() == source) return smoke.sinceTick();
        return now;
    }

    /** The live blockers minus one physical cloud (identity), so a cloud never hides its own center. */
    private static List<SightBlocker> without(List<SightBlocker> blockers, SightBlocker excluded) {
        List<SightBlocker> result = new ArrayList<>(blockers.size());
        for (SightBlocker blocker : blockers) if (blocker != excluded) result.add(blocker);
        return result;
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
