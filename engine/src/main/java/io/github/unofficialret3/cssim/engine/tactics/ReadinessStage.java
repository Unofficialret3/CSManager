package io.github.unofficialret3.cssim.engine.tactics;

/** A designated thrower's progress toward releasing utility-dependent teammates
 *  (roadmap I, P6/§7.4) — distinguishes a call being issued from the throw actually
 *  executing from its effect actually landing. */
public enum ReadinessStage {
    /** Received request without a matching physical throw. */ CALLED,
    /** Actual matching grenade in flight. */ THROWN,
    /** Actual effect available within its bounded release window. */ BLOOMED_OR_DETONATED,
    /** The physical release window has elapsed. */ EXPIRED
}
