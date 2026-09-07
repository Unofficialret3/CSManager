package io.github.unofficialret3.cssim.engine.core;

/** Why a round ended (roadmap C1: "Siegbedingungen"). */
public enum RoundEndReason {

    /** The planted bomb's fuse ran out before it was defused. */
    BOMB_EXPLODED,

    /** The planted bomb was successfully defused. */
    BOMB_DEFUSED,

    /** Every player on the losing side died before the bomb was planted. */
    ELIMINATION,

    /** The round timer expired with the bomb never planted. */
    TIME_EXPIRED
}
