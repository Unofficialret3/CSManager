package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.Mover;

/**
 * A player in a round: identity, side, movement, and attributes (roadmap C1, 1.8).
 * Deliberately minimal — weapons and AI don't exist yet (C2's catalog is separate data,
 * Block C5) — just enough for round rules and the duel model to operate on.
 */
public final class Player {

    /** CS's fixed starting health — a game rule, not a skill attribute. */
    public static final double FULL_HEALTH = 100.0;

    private final PlayerId id;
    private final Side side;
    private final Mover mover;
    private final Attributes attributes;
    private final Disposition disposition;
    private boolean alive = true;
    private double health = FULL_HEALTH;

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at, with a
     * neutral {@link Disposition} (roadmap F5) — a convenience for callers that don't
     * care about personality-level bias: most engine tests, {@code PlaceholderAi}
     * fixtures, and every {@code Roster}-loaded player until Block K generates real
     * dispositions.
     *
     * @param id         this player's identifier
     * @param side       this player's team side
     * @param mover      this player's position and movement
     * @param attributes this player's skill attributes
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes) {
        this(id, side, mover, attributes, Disposition.NEUTRAL);
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at.
     *
     * @param id          this player's identifier
     * @param side        this player's team side
     * @param mover       this player's position and movement
     * @param attributes  this player's skill attributes
     * @param disposition this player's disposition (roadmap F5) — what they want to do,
     *                    distinct from {@code attributes}' what they're capable of
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition) {
        this.id = id;
        this.side = side;
        this.mover = mover;
        this.attributes = attributes;
        this.disposition = disposition;
    }

    /**
     * Returns this player's identifier.
     *
     * @return the {@link PlayerId}
     */
    public PlayerId id() {
        return id;
    }

    /**
     * Returns this player's team side.
     *
     * @return the {@link Side}
     */
    public Side side() {
        return side;
    }

    /**
     * Returns this player's position and movement.
     *
     * @return the {@link Mover}
     */
    public Mover mover() {
        return mover;
    }

    /**
     * Returns this player's skill attributes.
     *
     * @return the {@link Attributes}
     */
    public Attributes attributes() {
        return attributes;
    }

    /**
     * Returns this player's disposition.
     *
     * @return the {@link Disposition}
     */
    public Disposition disposition() {
        return disposition;
    }

    /**
     * Returns whether this player is still alive.
     *
     * @return {@code true} if alive
     */
    public boolean alive() {
        return alive;
    }

    /**
     * Returns this player's current health. Fresh at {@link #FULL_HEALTH} for every new
     * round — health doesn't carry between rounds, only within one life.
     *
     * @return the current health, in {@code [0, FULL_HEALTH]}
     */
    public double health() {
        return health;
    }

    /**
     * Marks this player dead outright, regardless of remaining health. Package-private:
     * only {@link RoundState} calls this, so bomb-carry/plant/defuse fallout is always
     * handled alongside it.
     *
     * @throws IllegalStateException if this player is already dead
     */
    void kill() {
        if (!alive) {
            throw new IllegalStateException(id + " is already dead");
        }
        alive = false;
        health = 0;
    }

    /**
     * Reduces this player's health, killing them if it reaches zero. Package-private:
     * only {@link RoundState} calls this, for the same reason as {@link #kill()}.
     *
     * @param amount damage to apply, must be positive
     * @return {@code true} if this damage killed the player
     * @throws IllegalStateException    if this player is already dead
     * @throws IllegalArgumentException if {@code amount} is not positive
     */
    boolean takeDamage(double amount) {
        if (!alive) {
            throw new IllegalStateException(id + " is already dead");
        }
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException("amount must be positive, was " + amount);
        }
        health = Math.max(0, health - amount);
        if (health <= 0) {
            alive = false;
        }
        return !alive;
    }
}
