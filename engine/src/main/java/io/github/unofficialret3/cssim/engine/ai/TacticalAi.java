package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Carried;
import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Dropped;
import io.github.unofficialret3.cssim.engine.core.Planted;
import io.github.unofficialret3.cssim.engine.core.Planting;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundDriver;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.perception.Perception;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link RoundDriver} implementing roadmap F1's full Action-Set: {@link Push},
 * {@link Hold}, {@link Rotate}, {@link Fallback}, {@link Trade}, {@link Peek},
 * {@link Reposition}, {@link Plant}, {@link Defuse}, {@link PickupBomb}. Replaces
 * {@code PlaceholderAi} and F1's own first-stage {@code DisengageAi} reflex in
 * production (both remain elsewhere: {@code PlaceholderAi} as a deliberately-dumb test
 * fixture for combat-mechanic tests unrelated to tactics; {@code DisengageAi} is
 * retired outright, its exact behavior now {@link Fallback}).
 *
 * <p>Chooses one action per player via a fixed-priority heuristic chain — an honest
 * placeholder for F2's real utility-scoring framework (Considerations, response curves,
 * JSON weights), which doesn't exist yet. A chosen action is held for at least
 * {@link #COMMIT_TICKS} before being reconsidered, unless a strong trigger (damage
 * taken, a newly-acquired combat target, or a bomb-state change) forces an earlier
 * re-evaluation — the roadmap's own "Praktische Falle" warns that switching actions
 * with no commitment at all causes constant flip-flopping; this is a minimal, hardcoded
 * stand-in for F4's real hysteresis framework, not that framework itself.
 *
 * <p>Needs the owning {@link RoundSimulator} for belief/combat-status reads (the same
 * two-phase construction as {@code KnowledgeBasedFacing}): build this driver first,
 * construct the simulator with it, then call {@link #attachSimulator} once before the
 * first tick.
 */
public final class TacticalAi implements RoundDriver {

    /** Health fraction below which {@link Fallback} triggers. Ported from the retired
     *  {@code DisengageAi}'s identical placeholder constant. */
    static final double FALLBACK_HEALTH_FRACTION = 0.4;
    /** Minimum ticks a chosen action is held before being reconsidered, absent a strong
     *  trigger. Placeholder — a stand-in for F4's real commitment framework. */
    static final int COMMIT_TICKS = 30;
    /** How long a {@link Peek} holds at the neighboring zone's boundary before returning. */
    static final int PEEK_HOLD_TICKS = 20;
    /** Minimum ticks between two {@link Peek}s by the same player. */
    static final int PEEK_COOLDOWN_TICKS = 60;
    /** {@link Peek} triggers when {@code BeliefState.stillUnaccounted} is within this
     *  much of the full enemy count — "essentially no confident read on anyone." */
    static final double PEEK_ACCOUNTED_THRESHOLD = 0.5;
    /** Minimum decayed confidence for a belief to justify {@link Rotate}. */
    static final double ROTATE_CONFIDENCE_THRESHOLD = 0.5;
    /** Minimum ticks between two {@link Reposition}s by the same player. */
    static final int REPOSITION_COOLDOWN_TICKS = 90;

    private enum PeekPhase { GOING_OUT, HOLDING, RETURNING }

    /** Mutable per-player runtime state; mirrors {@code RoundSimulator}'s own private
     *  {@code FireState} pattern — a value-type {@link TacticalAction} plus whatever
     *  bookkeeping executing it needs. */
    private static final class Execution {
        private TacticalAction action;
        private int committedAtTick;
        private PeekPhase peekPhase;
        private int peekHoldUntilTick;
    }

    private final GridMap map;
    private final List<Player> players;
    private final List<Player> ordered;
    private final ZoneId siteA;
    private final ZoneId siteB;
    private final Map<PlayerId, ZoneId> defaultObjective = new LinkedHashMap<>();
    private final Map<PlayerId, Execution> executions = new LinkedHashMap<>();
    private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
    private final Map<PlayerId, Position> lastPosition = new LinkedHashMap<>();
    private final Map<PlayerId, ZoneId> currentZone = new LinkedHashMap<>();
    private final Map<PlayerId, ZoneId> previousZone = new LinkedHashMap<>();
    private final Map<PlayerId, Double> lastHealth = new LinkedHashMap<>();
    private final Map<PlayerId, Boolean> hadTargetLastTick = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastPeekTick = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastRepositionTick = new LinkedHashMap<>();
    private Class<? extends BombState> lastBombStateClass;
    private RoundSimulator simulator;

    /**
     * Assigns every player a default objective and creates their execution state.
     *
     * @param map     the map being played
     * @param players every player in the round, in any order
     * @param siteA   one bomb site zone
     * @param siteB   the other bomb site zone
     */
    public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB) {
        this.map = map;
        this.players = players;
        this.ordered = players.stream().sorted(Comparator.comparingInt(p -> p.id().value())).toList();
        this.siteA = siteA;
        this.siteB = siteB;
        assignObjectives(players.stream().filter(p -> p.side() == Side.T).toList());
        assignObjectives(players.stream().filter(p -> p.side() == Side.CT).toList());
        for (Player player : players) {
            executions.put(player.id(), new Execution());
            facing.put(player.id(), 0.0);
            lastPosition.put(player.id(), player.mover().position());
            lastHealth.put(player.id(), player.health());
            hadTargetLastTick.put(player.id(), false);
            lastPeekTick.put(player.id(), Integer.MIN_VALUE / 2);
            lastRepositionTick.put(player.id(), Integer.MIN_VALUE / 2);
        }
    }

    private void assignObjectives(List<Player> side) {
        for (int i = 0; i < side.size(); i++) {
            defaultObjective.put(side.get(i).id(), i % 2 == 0 ? siteA : siteB);
        }
    }

    /**
     * Completes this driver's two-phase construction: supplies the {@link RoundSimulator}
     * that owns this round, so {@link #advanceOneTick} can read combat status and belief
     * state from it (needed for {@link Trade}, {@link Rotate}, {@link Peek}, and the
     * "just acquired a target" strong trigger). Must be called exactly once, after the
     * simulator is constructed with this driver and before the first
     * {@code advanceOneTick} call. Calling {@code advanceOneTick} beforehand is not an
     * error — those situational actions just never trigger until this is called.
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
     * @return this player's movement-derived facing, in degrees — a fallback for
     *         whichever facing decorator wraps this driver, mirroring how
     *         {@code PlaceholderAi} derives its own
     */
    @Override
    public double facingDegrees(PlayerId playerId) {
        return facing.get(playerId);
    }

    /**
     * Re-evaluates and executes every living player's tactical action for one tick.
     *
     * @param round the round to act within
     */
    @Override
    public void advanceOneTick(RoundState round) {
        int now = simulator != null ? simulator.currentTick() : 0;
        PlayerId bombFetcher = designatedBombFetcher(round);
        BombState bombState = round.bomb().state();
        boolean bombStateChanged = lastBombStateClass != null && !lastBombStateClass.equals(bombState.getClass());
        lastBombStateClass = bombState.getClass();

        for (Player player : ordered) {
            if (!player.alive() || round.isImmobilized(player.id())) {
                // Real CS allows neither moving nor shooting while planting/defusing, and
                // neither can be voluntarily cancelled - there's nothing to decide or do
                // until it resolves (or death interrupts it, handled by RoundState itself).
                continue;
            }
            Execution exec = executions.get(player.id());
            boolean strongTrigger = detectStrongTrigger(player, bombStateChanged, now);
            boolean dueForReview = exec.action == null || strongTrigger || now - exec.committedAtTick >= COMMIT_TICKS;
            if (dueForReview) {
                commit(exec, chooseAction(player, round, bombFetcher, now), now);
            }
            execute(player, exec, round, now, dueForReview);
            player.mover().advanceOneTick();
        }

        for (Player player : ordered) {
            if (!player.alive()) {
                continue;
            }
            trackZone(player);
            updateFacing(player);
            lastHealth.put(player.id(), player.health());
            hadTargetLastTick.put(player.id(),
                    simulator != null && simulator.combatStatusOf(player.id()).target() != null);
        }
    }

    // ---- Decision --------------------------------------------------------------------

    private TacticalAction chooseAction(Player player, RoundState round, PlayerId bombFetcher, int now) {
        BombState bombState = round.bomb().state();
        if (player.side() == Side.CT && (bombState instanceof Planted
                || (bombState instanceof Defusing defusing && defusing.defuserId().equals(player.id())))) {
            return new Defuse();
        }
        if (player.side() == Side.T && ((bombState instanceof Carried carried && carried.carrierId().equals(player.id()))
                || (bombState instanceof Planting planting && planting.planterId().equals(player.id())))) {
            return new Plant();
        }
        if (player.side() == Side.T && player.id().equals(bombFetcher)) {
            return new PickupBomb();
        }
        if (player.health() < FALLBACK_HEALTH_FRACTION * Player.FULL_HEALTH) {
            ZoneId fallbackZone = previousZone.get(player.id());
            if (fallbackZone != null) {
                return new Fallback(fallbackZone);
            }
        }
        ZoneId objective = defaultObjective.get(player.id());
        ZoneId myZone = Perception.zoneOf(map, player);
        // Peek/Reposition are things you do FROM your held objective, not detours on the
        // way to it - gating them on "already arrived" is what stops a player from
        // getting sidetracked (and stuck behind Peek's/Reposition's own cooldowns)
        // before ever actually reaching or holding their objective at all.
        boolean atObjective = myZone != null && myZone.equals(objective);
        if (simulator != null) {
            Optional<ZoneId> tradeZone = freshDeathInfoZone(player, now);
            if (tradeZone.isPresent()) {
                return new Trade(tradeZone.get());
            }
            ZoneId otherSite = objective.equals(siteA) ? siteB : siteA;
            if (simulator.combatStatusOf(player.id()).target() == null
                    && hasConfidentBeliefInZone(player, otherSite, now)) {
                return new Rotate(otherSite);
            }
            if (atObjective && myZone != null && shouldPeek(player, round, now)) {
                List<ZoneId> neighbors = map.zoneNeighbors(myZone);
                if (!neighbors.isEmpty()) {
                    lastPeekTick.put(player.id(), now);
                    return new Peek(myZone, pickPeekTarget(player, neighbors));
                }
            }
        }
        if (atObjective && !player.mover().isMoving()
                && now - lastRepositionTick.get(player.id()) >= REPOSITION_COOLDOWN_TICKS) {
            Optional<GridPosition> alternate = pickRepositionCell(player);
            if (alternate.isPresent()) {
                lastRepositionTick.put(player.id(), now);
                return new Reposition(alternate.get());
            }
        }
        return player.side() == Side.T ? new Push(objective) : new Hold(objective);
    }

    private boolean detectStrongTrigger(Player player, boolean bombStateChanged, int now) {
        if (bombStateChanged) {
            return true;
        }
        Double previousHealth = lastHealth.get(player.id());
        if (previousHealth != null && player.health() < previousHealth) {
            return true;
        }
        if (simulator != null) {
            boolean hasTargetNow = simulator.combatStatusOf(player.id()).target() != null;
            Boolean hadTarget = hadTargetLastTick.get(player.id());
            if (Boolean.FALSE.equals(hadTarget) && hasTargetNow) {
                return true;
            }
            // A teammate just dying is what makes Trade worth reconsidering right away -
            // without this, it would only ever fire by coincidence with another trigger.
            if (freshDeathInfoZone(player, now).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private Optional<ZoneId> freshDeathInfoZone(Player player, int now) {
        BeliefState beliefs = simulator.beliefStateOf(player.id());
        for (Player candidate : players) {
            if (candidate.side() == player.side()) {
                continue;
            }
            Optional<EnemyBelief> belief = beliefs.beliefAbout(candidate.id());
            if (belief.isPresent()) {
                EnemyBelief b = belief.get();
                if (b.source() == InfoSource.DEATH_INFO && now - b.lastUpdatedTick() <= 1) {
                    return Optional.of(b.lastKnownZone());
                }
            }
        }
        return Optional.empty();
    }

    private boolean hasConfidentBeliefInZone(Player player, ZoneId zone, int now) {
        BeliefState beliefs = simulator.beliefStateOf(player.id());
        double gameSense = player.attributes().gameSense();
        for (Player candidate : players) {
            if (candidate.side() == player.side()) {
                continue;
            }
            Optional<EnemyBelief> belief = beliefs.beliefAbout(candidate.id());
            if (belief.isPresent() && zone.equals(belief.get().lastKnownZone())
                    && BeliefState.decayedConfidence(belief.get(), now, gameSense) >= ROTATE_CONFIDENCE_THRESHOLD) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldPeek(Player player, RoundState round, int now) {
        if (simulator.combatStatusOf(player.id()).target() != null) {
            return false;
        }
        if (now - lastPeekTick.get(player.id()) < PEEK_COOLDOWN_TICKS) {
            return false;
        }
        Side opposingSide = player.side() == Side.T ? Side.CT : Side.T;
        List<PlayerId> aliveEnemyIds = round.livingPlayers(opposingSide).stream().map(Player::id).toList();
        if (aliveEnemyIds.isEmpty()) {
            return false;
        }
        double unaccounted = simulator.beliefStateOf(player.id())
                .stillUnaccounted(aliveEnemyIds, now, player.attributes().gameSense());
        return unaccounted >= aliveEnemyIds.size() - PEEK_ACCOUNTED_THRESHOLD;
    }

    private ZoneId pickPeekTarget(Player player, List<ZoneId> neighbors) {
        BeliefState beliefs = simulator.beliefStateOf(player.id());
        for (Player candidate : players) {
            if (candidate.side() == player.side()) {
                continue;
            }
            Optional<EnemyBelief> belief = beliefs.beliefAbout(candidate.id());
            if (belief.isPresent() && neighbors.contains(belief.get().lastKnownZone())) {
                return belief.get().lastKnownZone();
            }
        }
        return neighbors.get(0);
    }

    private PlayerId designatedBombFetcher(RoundState round) {
        if (!(round.bomb().state() instanceof Dropped dropped)) {
            return null;
        }
        Player nearest = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Player candidate : round.livingPlayers(Side.T)) {
            double distance = distanceBetween(candidate.mover().position(), dropped.position());
            if (nearest == null || distance < bestDistance
                    || (distance == bestDistance && candidate.id().value() < nearest.id().value())) {
                nearest = candidate;
                bestDistance = distance;
            }
        }
        return nearest == null ? null : nearest.id();
    }

    // ---- Execution -------------------------------------------------------------------

    private void execute(Player player, Execution exec, RoundState round, int now, boolean justCommitted) {
        switch (exec.action) {
            case Push push -> moveToZoneAndStop(player, push.zone(), justCommitted);
            case Hold hold -> moveToZoneAndStop(player, hold.zone(), justCommitted);
            case Rotate rotate -> moveToZoneAndStop(player, rotate.zone(), justCommitted);
            case Fallback fallback -> moveToZoneAndStop(player, fallback.zone(), justCommitted);
            case Trade trade -> moveToZoneAndStop(player, trade.zone(), justCommitted);
            case Reposition reposition -> moveToCellAndStop(player, reposition.cell(), justCommitted);
            case Peek peek -> executePeek(player, exec, peek, now);
            case Plant ignored -> pursuePlant(player, round, justCommitted);
            case Defuse ignored -> pursueDefuse(player, round, justCommitted);
            case PickupBomb ignored -> pursuePickup(player, round, justCommitted);
        }
    }

    private void executePeek(Player player, Execution exec, Peek peek, int now) {
        if (exec.peekPhase == null) {
            exec.peekPhase = PeekPhase.GOING_OUT;
            pathTo(player, nearestCellInZone(player, peek.intoZone()));
        }
        switch (exec.peekPhase) {
            case GOING_OUT -> {
                if (!player.mover().isMoving()) {
                    exec.peekPhase = PeekPhase.HOLDING;
                    exec.peekHoldUntilTick = now + PEEK_HOLD_TICKS;
                }
            }
            case HOLDING -> {
                if (now >= exec.peekHoldUntilTick) {
                    exec.peekPhase = PeekPhase.RETURNING;
                    pathTo(player, nearestCellInZone(player, peek.fromZone()));
                }
            }
            case RETURNING -> {
                // Mover finishes the return leg on its own; the next due-for-review
                // check (commit window, or a strong trigger) picks a fresh action.
            }
        }
    }

    private void pursuePlant(Player player, RoundState round, boolean force) {
        if (force || !player.mover().isMoving()) {
            ZoneId zone = Perception.zoneOf(map, player);
            boolean onSite = zone != null && (zone.equals(siteA) || zone.equals(siteB));
            if (!onSite) {
                pathTo(player, nearestCellInZone(player, nearestSiteTo(player)));
            }
        }
        try {
            round.startPlant(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // not yet standing on a site, or already planting - fine, retry next tick
        }
    }

    private void pursueDefuse(Player player, RoundState round, boolean force) {
        if (round.bomb().state() instanceof Planted planted && (force || !player.mover().isMoving())
                && !map.gridPositionOf(player.mover().position()).equals(planted.position())) {
            Pathfinder.findPath(map, map.gridPositionOf(player.mover().position()), planted.position())
                    .ifPresent(player.mover()::followPath);
        }
        try {
            round.startDefuse(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // not yet at the bomb, or already defusing - fine, retry next tick
        }
    }

    private void pursuePickup(Player player, RoundState round, boolean force) {
        if (round.bomb().state() instanceof Dropped dropped && (force || !player.mover().isMoving())) {
            GridPosition bombCell = map.gridPositionOf(dropped.position());
            if (!map.gridPositionOf(player.mover().position()).equals(bombCell)) {
                Pathfinder.findPath(map, map.gridPositionOf(player.mover().position()), bombCell)
                        .ifPresent(player.mover()::followPath);
            }
        }
        try {
            round.pickupBomb(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // bomb isn't dropped anymore, or not yet at it - fine, retry next tick
        }
    }

    private void moveToZoneAndStop(Player player, ZoneId zone, boolean force) {
        if (zone.equals(Perception.zoneOf(map, player))) {
            return;
        }
        if (!force && player.mover().isMoving()) {
            return;
        }
        pathTo(player, nearestCellInZone(player, zone));
    }

    private void moveToCellAndStop(Player player, GridPosition cell, boolean force) {
        if (cell.equals(map.gridPositionOf(player.mover().position()))) {
            return;
        }
        if (!force && player.mover().isMoving()) {
            return;
        }
        pathTo(player, Optional.of(cell));
    }

    private void pathTo(Player player, Optional<GridPosition> target) {
        target.ifPresent(cell -> Pathfinder.findPath(map, map.gridPositionOf(player.mover().position()), cell)
                .ifPresent(player.mover()::followPath));
    }

    private Optional<GridPosition> nearestCellInZone(Player player, ZoneId zone) {
        List<GridPosition> candidates = map.walkableCellsInZone(zone);
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        GridPosition start = map.gridPositionOf(player.mover().position());
        GridPosition best = candidates.get(0);
        double bestDistance = gridDistance(start, best);
        for (GridPosition candidate : candidates) {
            double distance = gridDistance(start, candidate);
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return Optional.of(best);
    }

    private Optional<GridPosition> pickRepositionCell(Player player) {
        ZoneId zone = Perception.zoneOf(map, player);
        if (zone == null) {
            return Optional.empty();
        }
        GridPosition current = map.gridPositionOf(player.mover().position());
        GridPosition farthest = null;
        double bestDistance = -1;
        for (GridPosition candidate : map.walkableCellsInZone(zone)) {
            if (candidate.equals(current)) {
                continue;
            }
            double distance = gridDistance(current, candidate);
            if (distance > bestDistance) {
                farthest = candidate;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(farthest);
    }

    private ZoneId nearestSiteTo(Player player) {
        Position pos = player.mover().position();
        Position centerA = map.zoneCenter(siteA);
        Position centerB = map.zoneCenter(siteB);
        double distanceA = Math.hypot(pos.x() - centerA.x(), pos.y() - centerA.y());
        double distanceB = Math.hypot(pos.x() - centerB.x(), pos.y() - centerB.y());
        return distanceA <= distanceB ? siteA : siteB;
    }

    private static double gridDistance(GridPosition a, GridPosition b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private static double distanceBetween(Position a, Position b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private void commit(Execution exec, TacticalAction action, int now) {
        exec.action = action;
        exec.committedAtTick = now;
        exec.peekPhase = null;
    }

    // ---- Tracking --------------------------------------------------------------------

    private void trackZone(Player player) {
        ZoneId zoneNow = Perception.zoneOf(map, player);
        if (zoneNow == null) {
            return;
        }
        ZoneId zoneBefore = currentZone.get(player.id());
        if (zoneBefore != null && !zoneBefore.equals(zoneNow)) {
            previousZone.put(player.id(), zoneBefore);
        }
        currentZone.put(player.id(), zoneNow);
    }

    private void updateFacing(Player player) {
        Position current = player.mover().position();
        Position previous = lastPosition.get(player.id());
        double dx = current.x() - previous.x();
        double dy = current.y() - previous.y();
        if (Math.hypot(dx, dy) > 1e-6) {
            facing.put(player.id(), Math.toDegrees(Math.atan2(dy, dx)));
        }
        lastPosition.put(player.id(), current);
    }
}
