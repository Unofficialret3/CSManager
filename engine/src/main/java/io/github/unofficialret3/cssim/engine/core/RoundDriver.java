package io.github.unofficialret3.cssim.engine.core;

/**
 * Movement and facing policy invoked once per simulation tick, before combat.
 * Implementations must be deterministic and use simulation ticks, never wall time.
 * The same player objects and map must be shared with the owning RoundSimulator.
 */
public interface RoundDriver {
    /**
     * Advances living players' movement and round interactions.
     * @param round current round; dead players must remain stationary
     */
    void advanceOneTick(RoundState round);

    /**
     * Reads the player's facing independently of combat targeting.
     * @param playerId round player
     * @return clockwise degrees from east
     * @throws IllegalArgumentException if the player is unknown
     */
    double facingDegrees(PlayerId playerId);
}
