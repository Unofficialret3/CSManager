package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;

/**
 * A round's rules: timer, bomb pickup/plant/defuse, win conditions (roadmap C1).
 * Standalone and tick-driven — like {@code Pathfinder}/{@code Mover}/{@code LineOfSight}
 * before it, not yet wired into {@link Engine}'s tick loop. That integration is C5's
 * job; for now {@link #applyDamage} (health-based, e.g. from a resolved
 * {@code engine.combat.DuelModel} fight) and {@link #reportDeath} (outright) let tests
 * and later combat code drive deaths directly, both sharing the same bomb-fallout
 * handling.
 */
public final class RoundState {

    private final RoundRules rules;
    private final GridMap map;
    private final List<Player> players;
    private final Bomb bomb;
    private final RoundPressureContext pressureContext;
    private int roundTicksRemaining;
    private RoundOutcome outcome;

    /**
     * Starts a new round.
     *
     * @param rules         the round's timings and bomb sites
     * @param map           the map being played, for zone/position lookups
     * @param players       every player in the round
     * @param bombCarrierId the T who starts the round carrying the bomb
     */
    public RoundState(RoundRules rules, GridMap map, List<Player> players, PlayerId bombCarrierId) {
        this(rules, map, players, bombCarrierId, RoundPressureContext.NEUTRAL);
    }

    /**
     * Returns this round's immutable timing rules — public round state (timers, plant/
     * defuse durations, bomb sites) every participant knows.
     *
     * @return the round rules
     */
    public RoundRules rules() {
        return rules;
    }

    /** Starts a round with an immutable public score/importance snapshot.
     * @param rules round timings
     * @param map spatial input
     * @param players actors in deterministic roster order
     * @param bombCarrierId initial carrier
     * @param pressureContext public context captured before this round
     * @throws NullPointerException if pressureContext is null
     */
    public RoundState(RoundRules rules, GridMap map, List<Player> players, PlayerId bombCarrierId,
            RoundPressureContext pressureContext) {
        this.pressureContext = java.util.Objects.requireNonNull(pressureContext);
        this.rules = rules;
        this.map = map;
        this.players = players;
        this.bomb = new Bomb(rules, bombCarrierId);
        this.roundTicksRemaining = rules.roundTimeTicks();
    }

    /**
     * Returns the public round clock: ticks left before the round times out. Frozen once
     * the bomb is planted (only a defuse or detonation ends a planted round), so it is
     * meaningful as a deadline only before a plant — a read-only accessor for objective
     * deadline checks (roadmap §2.1-D), never mutated by callers.
     *
     * @return the remaining round-time ticks
     */
    public int roundTicksRemaining() {
        return roundTicksRemaining;
    }

    /** Returns the immutable pre-round score/importance context.
     * @return public context; neutral for standalone diagnostics
     */
    public RoundPressureContext pressureContext() { return pressureContext; }

    /**
     * Returns the bomb's current state.
     *
     * @return the {@link Bomb}
     */
    public Bomb bomb() {
        return bomb;
    }

    /**
     * Returns every player in the round, dead or alive — the full roster is kept for
     * the round's lifetime (roadmap C5: removing on death would be exactly the kind of
     * mid-iteration list mutation the determinism rules exist to avoid). Filter by
     * {@link Player#alive()} yourself, or use {@link #livingPlayers(Side)}.
     *
     * @return an unmodifiable view of every player
     */
    public List<Player> players() {
        return List.copyOf(players);
    }

    /**
     * Returns the living players on one side, in roster order. The natural input for
     * anything that must not act through a corpse — targeting, movement, trade
     * eligibility.
     *
     * @param side the side to filter to
     * @return a new list of that side's currently-alive players
     */
    public List<Player> livingPlayers(Side side) {
        List<Player> living = new ArrayList<>();
        for (Player player : players) {
            if (player.side() == side && player.alive()) {
                living.add(player);
            }
        }
        return living;
    }

    /**
     * Returns whether the round has ended.
     *
     * @return {@code true} if a win condition has been met
     */
    public boolean isOver() {
        return outcome != null;
    }

    /**
     * Returns the finished round's result.
     *
     * @return the {@link RoundOutcome}
     * @throws IllegalStateException if the round is not over yet
     */
    public RoundOutcome outcome() {
        if (outcome == null) {
            throw new IllegalStateException("round is not over yet");
        }
        return outcome;
    }

    /**
     * Advances the round by one tick: the bomb's timers, then whichever win condition
     * that unlocks. Does nothing once {@link #isOver()}.
     */
    public void advanceOneTick() {
        if (isOver()) {
            return;
        }

        bomb.advanceOneTick();

        if (bomb.state() instanceof Exploded) {
            outcome = new RoundOutcome(Side.T, RoundEndReason.BOMB_EXPLODED);
            return;
        }
        if (bomb.state() instanceof Defused) {
            outcome = new RoundOutcome(Side.CT, RoundEndReason.BOMB_DEFUSED);
            return;
        }

        boolean bombPlanted = bomb.state() instanceof Planted || bomb.state() instanceof Defusing;
        if (bombPlanted) {
            return; // once planted, only a defuse or detonation end the round
        }

        roundTicksRemaining--;
        if (roundTicksRemaining <= 0) {
            outcome = new RoundOutcome(Side.CT, RoundEndReason.TIME_EXPIRED);
            return;
        }
        if (allDead(Side.T)) {
            outcome = new RoundOutcome(Side.CT, RoundEndReason.ELIMINATION);
        } else if (allDead(Side.CT)) {
            outcome = new RoundOutcome(Side.T, RoundEndReason.ELIMINATION);
        }
    }

    /**
     * Starts planting. The bomb site is read from the planter's current position, not
     * passed in — a player can only plant where they actually stand.
     *
     * @param planterId the player attempting to plant
     * @throws IllegalStateException if {@code planterId} isn't alive, isn't T, isn't
     *                                carrying the bomb, or isn't standing on a bomb site
     */
    public void startPlant(PlayerId planterId) {
        Player planter = requireAlivePlayer(planterId);
        requireSide(planter, Side.T, "plant");
        GridPosition cell = map.gridPositionOf(planter.mover().position());
        ZoneId zone = map.cellAt(cell.x(), cell.y()).zoneId();
        if (zone == null || !rules.isBombSite(zone)) {
            throw new IllegalStateException(planterId + " is not standing on a bomb site");
        }
        bomb.startPlant(planterId, cell, zone);
    }

    /**
     * Starts defusing.
     *
     * @param defuserId the player attempting to defuse
     * @throws IllegalStateException if {@code defuserId} isn't alive, isn't CT, the bomb
     *                                isn't planted, or they're not standing on it
     */
    public void startDefuse(PlayerId defuserId) {
        Player defuser = requireAlivePlayer(defuserId);
        requireSide(defuser, Side.CT, "defuse");
        if (!(bomb.state() instanceof Planted planted)) {
            throw new IllegalStateException("bomb is not planted");
        }
        if (!map.gridPositionOf(defuser.mover().position()).equals(planted.position())) {
            throw new IllegalStateException(defuserId + " is not at the bomb");
        }
        bomb.startDefuse(defuserId, defuser.defuseTicks(rules.defuseTicks()));
    }

    /**
     * Returns whether a player is currently locked into planting or defusing — real CS
     * allows neither shooting nor moving during either animation (interrupted only by
     * death, which {@link #applyDamage}/{@link #reportDeath} already handle via
     * {@link #handleDeathFallout}). This is a query only: nothing here enforces it by
     * itself. {@code RoundSimulator} reads it to exclude the player from acquiring or
     * firing; a {@code RoundDriver} is expected to read it too, to withhold movement —
     * the same trust boundary this codebase already extends to any driver's movement
     * authority (roadmap F0/F1).
     *
     * @param playerId the player to check
     * @return {@code true} if {@code playerId} is the current planter (bomb
     *         {@link Planting}) or defuser (bomb {@link Defusing})
     */
    public boolean isImmobilized(PlayerId playerId) {
        BombState state = bomb.state();
        return (state instanceof Planting planting && planting.planterId().equals(playerId))
                || (state instanceof Defusing defusing && defusing.defuserId().equals(playerId));
    }

    /**
     * Picks up a dropped bomb.
     *
     * @param playerId the player attempting to pick up the bomb
     * @throws IllegalStateException if {@code playerId} isn't alive, isn't T, the bomb
     *                                isn't dropped, or they're not standing on it
     */
    public void pickupBomb(PlayerId playerId) {
        Player player = requireAlivePlayer(playerId);
        requireSide(player, Side.T, "carry the bomb");
        if (!(bomb.state() instanceof Dropped dropped)) {
            throw new IllegalStateException("bomb is not dropped");
        }
        if (!map.gridPositionOf(player.mover().position()).equals(map.gridPositionOf(dropped.position()))) {
            throw new IllegalStateException(playerId + " is not at the bomb");
        }
        bomb.pickup(playerId);
    }

    /**
     * Marks a player dead outright (regardless of remaining health) and handles bomb
     * fallout: drops it if they were carrying or planting it, cancels an in-progress
     * defuse (without dropping the already-planted bomb) if they were the defuser.
     *
     * @param playerId the player who died
     * @throws IllegalArgumentException if {@code playerId} is unknown
     * @throws IllegalStateException    if that player is already dead
     */
    public void reportDeath(PlayerId playerId) {
        Player player = playerById(playerId);
        player.kill();
        handleDeathFallout(player);
    }

    /**
     * Applies damage to a player — e.g. the result of a resolved
     * {@code engine.combat.DuelModel} fight — killing them and handling the same bomb
     * fallout as {@link #reportDeath} if it brings their health to zero.
     *
     * @param playerId the player taking damage
     * @param amount   the damage to apply, must be positive
     * @throws IllegalArgumentException if {@code playerId} is unknown or {@code amount}
     *                                   is not positive
     * @throws IllegalStateException    if that player is already dead
     */
    public void applyDamage(PlayerId playerId, double amount) {
        Player player = playerById(playerId);
        if (player.takeDamage(amount)) {
            handleDeathFallout(player);
        }
    }

    private void handleDeathFallout(Player player) {
        PlayerId playerId = player.id();
        if (bomb.state() instanceof Carried carried && carried.carrierId().equals(playerId)) {
            bomb.drop(player.mover().position());
        } else if (bomb.state() instanceof Planting planting && planting.planterId().equals(playerId)) {
            bomb.cancelPlant();
            bomb.drop(player.mover().position());
        } else if (bomb.state() instanceof Defusing defusing && defusing.defuserId().equals(playerId)) {
            bomb.cancelDefuse();
        }
    }

    private boolean allDead(Side side) {
        return livingPlayers(side).isEmpty();
    }

    private Player playerById(PlayerId id) {
        for (Player player : players) {
            if (player.id().equals(id)) {
                return player;
            }
        }
        throw new IllegalArgumentException("unknown player " + id);
    }

    private Player requireAlivePlayer(PlayerId id) {
        Player player = playerById(id);
        if (!player.alive()) {
            throw new IllegalStateException(id + " is not alive");
        }
        return player;
    }

    private static void requireSide(Player player, Side side, String action) {
        if (player.side() != side) {
            throw new IllegalStateException(player.id() + " is not " + side + ", can't " + action);
        }
    }
}
