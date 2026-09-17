package io.github.unofficialret3.cssim.engine.tactics;

/**
 * A plan's declared style tags (roadmap I, I-B/§4.3) — read by Block I's later P5
 * IGL-preference matching, not by this slice; stored and validated now so that later
 * slice needs no schema migration.
 */
public enum TacticArchetype {
    DEFAULT, EXECUTE, SPLIT, RUSH, CONTACT_PLAY,
    LURK_HEAVY, UTILITY_HEAVY, SLOW_TEMPO, FAST_TEMPO,
    MID_CONTROL, RETAKE_ORIENTED, ECO_ADAPTED
}
