package io.github.unofficialret3.cssim.engine.core;

/**
 * A fixed placeholder-AI command (roadmap C5) — just enough for a round to run to
 * completion, not real decision-making. Real tactical decisions (which site, whether to
 * hold, when to rotate) belong to Block F's utility AI.
 */
public enum PlaceholderCommand {

    /** Path toward the A site. */
    GO_A,

    /** Path toward the B site. */
    GO_B,

    /** Stay at the current position. */
    HOLD
}
