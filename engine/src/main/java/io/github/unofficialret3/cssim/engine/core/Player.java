package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.Mover;

/**
 * A player in a round: identity, side, and movement (roadmap C1). Deliberately minimal —
 * weapons, attributes, and AI don't exist yet (C2, Block G, C5) — just enough for round
 * rules (timer, bomb, win conditions) to operate on.
 */
public final class Player {

    private final PlayerId id;
    private final Side side;
    private final Mover mover;
    private boolean alive = true;

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at.
     *
     * @param id    this player's identifier
     * @param side  this player's team side
     * @param mover this player's position and movement
     */
    public Player(PlayerId id, Side side, Mover mover) {
        this.id = id;
        this.side = side;
        this.mover = mover;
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
     * Returns whether this player is still alive.
     *
     * @return {@code true} if alive
     */
    public boolean alive() {
        return alive;
    }

    /**
     * Marks this player dead. Package-private: only {@link RoundState#reportDeath} calls
     * this, so bomb-carry/plant/defuse fallout is always handled alongside it.
     *
     * @throws IllegalStateException if this player is already dead
     */
    void kill() {
        if (!alive) {
            throw new IllegalStateException(id + " is already dead");
        }
        alive = false;
    }
}
