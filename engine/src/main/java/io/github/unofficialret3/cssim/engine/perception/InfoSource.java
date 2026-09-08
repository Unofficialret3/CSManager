package io.github.unofficialret3.cssim.engine.perception;

/**
 * Where a belief about an enemy's position came from (roadmap 1.7). {@link #SIGHT} is
 * direct observation; {@link #SOUND} and {@link #DEATH_INFO} are inferred from an event
 * at a known location; {@link #COMM} is secondhand, delayed and noised by the sender's
 * and receiver's {@code Communication} attribute (Block E3, not yet implemented);
 * {@link #INFERENCE} is deduced from other beliefs rather than observed directly (Block
 * E4, not yet implemented). Only {@link #SIGHT}, {@link #SOUND}, and
 * {@link #DEATH_INFO} are produced anywhere in the engine today (roadmap E1/E2) — the
 * other two constants exist because 1.7 already specifies the full five-source model,
 * not as unused scope.
 */
public enum InfoSource {
    /** Direct line of sight: the observer's own sight cone plus an unobstructed raycast. */
    SIGHT,
    /** Footsteps, gunfire, or a bomb plant heard within earshot. */
    SOUND,
    /** Reported by a teammate over the comms channel (Block E3). */
    COMM,
    /** Where a teammate's killer stood at the moment of death. */
    DEATH_INFO,
    /** Deduced from other beliefs rather than observed directly (Block E4). */
    INFERENCE
}
