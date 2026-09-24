package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * The round's bomb: a mutable holder around a {@link BombState}, transitioning as round
 * events happen (roadmap C1). Package-private mutators — only {@link RoundState} drives
 * transitions, so eligibility (is this player alive, on the right side, in the right
 * place) is always checked in exactly one place.
 */
public final class Bomb {

    private final RoundRules rules;
    private BombState state;

    Bomb(RoundRules rules, PlayerId initialCarrierId) {
        this.rules = rules;
        this.state = new Carried(initialCarrierId);
    }

    /**
     * Returns the bomb's current state.
     *
     * @return the current {@link BombState}
     */
    public BombState state() {
        return state;
    }

    /**
     * @throws IllegalStateException if the bomb isn't currently carried
     */
    void drop(Position position) {
        if (!(state instanceof Carried)) {
            throw new IllegalStateException("bomb is not carried, can't drop it: " + state);
        }
        state = new Dropped(position);
    }

    /**
     * @throws IllegalStateException if the bomb isn't currently dropped
     */
    void pickup(PlayerId playerId) {
        if (!(state instanceof Dropped)) {
            throw new IllegalStateException("bomb is not dropped, can't pick it up: " + state);
        }
        state = new Carried(playerId);
    }

    /**
     * @throws IllegalStateException if {@code planterId} isn't the current carrier
     */
    void startPlant(PlayerId planterId, GridPosition position, ZoneId site) {
        if (!(state instanceof Carried carried) || !carried.carrierId().equals(planterId)) {
            throw new IllegalStateException("player " + planterId + " is not carrying the bomb: " + state);
        }
        state = new Planting(planterId, position, site, rules.plantTicks());
    }

    /**
     * @throws IllegalStateException if the bomb isn't currently being planted
     */
    void cancelPlant() {
        if (!(state instanceof Planting planting)) {
            throw new IllegalStateException("bomb is not being planted: " + state);
        }
        state = new Carried(planting.planterId());
    }

    /**
     * @throws IllegalStateException if the bomb isn't currently planted
     */
    void startDefuse(PlayerId defuserId) {
        startDefuse(defuserId, rules.defuseTicks());
    }

    /** RoundState supplies the actual player's kit-dependent duration. */
    void startDefuse(PlayerId defuserId, int durationTicks) {
        if (durationTicks <= 0) throw new IllegalArgumentException("Defuse duration must be positive");
        if (!(state instanceof Planted planted)) {
            throw new IllegalStateException("bomb is not planted, can't defuse it: " + state);
        }
        state = new Defusing(
                defuserId, planted.position(), planted.site(), planted.fuseTicksRemaining(), durationTicks);
    }

    /**
     * @throws IllegalStateException if the bomb isn't currently being defused
     */
    void cancelDefuse() {
        if (!(state instanceof Defusing defusing)) {
            throw new IllegalStateException("bomb is not being defused: " + state);
        }
        state = new Planted(defusing.position(), defusing.site(), defusing.fuseTicksRemaining());
    }

    /**
     * Advances channel/fuse timers by one tick, auto-completing planting, defusing, or
     * detonation as their countdowns reach zero. A no-op for states with no running
     * timer ({@link Carried}, {@link Dropped}, and the terminal states).
     */
    void advanceOneTick() {
        switch (state) {
            case Planting planting -> {
                int remaining = planting.ticksRemaining() - 1;
                state = remaining <= 0
                        ? new Planted(planting.position(), planting.site(), rules.bombFuseTicks())
                        : new Planting(planting.planterId(), planting.position(), planting.site(), remaining);
            }
            case Defusing defusing -> {
                int defuseRemaining = defusing.defuseTicksRemaining() - 1;
                int fuseRemaining = defusing.fuseTicksRemaining() - 1;
                if (defuseRemaining <= 0) {
                    state = new Defused();
                } else if (fuseRemaining <= 0) {
                    state = new Exploded();
                } else {
                    state = new Defusing(
                            defusing.defuserId(), defusing.position(), defusing.site(), fuseRemaining,
                            defuseRemaining);
                }
            }
            case Planted planted -> {
                int remaining = planted.fuseTicksRemaining() - 1;
                state = remaining <= 0
                        ? new Exploded()
                        : new Planted(planted.position(), planted.site(), remaining);
            }
            case Carried ignored -> {
            }
            case Dropped ignored -> {
            }
            case Defused ignored -> {
            }
            case Exploded ignored -> {
            }
        }
    }
}
