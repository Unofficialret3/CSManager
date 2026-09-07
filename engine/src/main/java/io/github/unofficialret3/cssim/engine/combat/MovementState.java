package io.github.unofficialret3.cssim.engine.combat;

/**
 * A combatant's own movement state at the moment of engagement (roadmap 1.6: one of the
 * modulators of {@code t_aim}). Reflects the shooter's own stability, not the target's
 * movement — the dominant real-world effect ("moving inaccuracy") is what you do to your
 * own aim, not what the target does to your ability to track them.
 */
public enum MovementState {

    /** Not moving — the steadiest state. */
    STANDING,

    /** Moving a moment ago, now still — settling, not fully steady yet. */
    JUST_STOPPED,

    /** Walking. */
    WALKING,

    /** Running — the least steady state. */
    RUNNING
}
