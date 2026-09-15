package io.github.unofficialret3.cssim.engine.core;

/** Which grenade type a utility event is about (roadmap Block H). */
public enum UtilityKind {
    /** A dynamic LOS occluder (roadmap H1). */
    SMOKE,
    /** Two-phase blindness/reaction-penalty state on the player (roadmap H2). */
    FLASH,
    /** A temporary damage/path-cost fire zone (roadmap H3). */
    MOLOTOV
}
