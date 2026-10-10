package io.github.unofficialret3.cssim.viewer;

/** How a manager-owned series is consumed; all modes drive the same engine and the same official completion path. */
public enum MatchMode {
    /** Stops at the team-A decision barriers (veto, side, buy, tactic). */
    CONTROL,
    /** Accepts all recommendations and renders paced. */
    WATCH,
    /** Accepts all recommendations and drains on a background worker without rendering engine state. */
    INSTANT
}
