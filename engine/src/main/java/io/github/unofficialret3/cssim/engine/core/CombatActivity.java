package io.github.unofficialret3.cssim.engine.core;

/**
 * A transition or actual firing quantum in an ongoing engagement. FIRED represents
 * one expected landed hit, not a physical shot count; miss cost is in its interval.
 * Its immediately following Damage and optional Kill share this firing timestamp,
 * though those event types retain only the enclosing tick. At round completion,
 * ROUND_OVER may occur at offset zero on the next tick boundary.
 * @param tickIndex zero-based simulation interval
 * @param offsetMs offset within that 100-ms interval (zero at its start)
 * @param player acting player
 * @param target affected target
 * @param kind transition reason
 */
public record CombatActivity(int tickIndex, double offsetMs, PlayerId player, PlayerId target, Kind kind) implements Event {
    /** Explicit reasons let viewers distinguish escape, death and firing. */
    public enum Kind {
        /** Acquired a visible target and started reacting/aiming. */
        ACQUIRED,
        /** Directed visibility was lost; pending direct fire is cancelled. */
        DISENGAGED,
        /** A firing quantum actually occurred, immediately followed by damage. */
        FIRED,
        /** Target died; remaining actions against that target were cancelled. */
        TARGET_DOWN,
        /** Shooter died; all its remaining actions were cancelled. */
        DIED,
        /** Round ended; no remaining fire is allowed. */
        ROUND_OVER
    }
}
