package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/** Explicit boundaries for shared-owner rounds; ordinary round events retain their shape.
 * @param tickIndex global tick
 * @param context round identity and clock origin
 * @param kind boundary type; ABORTED does not imply a winner
 */
public record RoundLifecycle(int tickIndex, RoundContext context, Kind kind) implements Event {
    /** Boundary meanings for consumers. */
    public enum Kind {
        /** Both tactic inputs committed and fresh actors assembled. */
        STARTED,
        /** Actual RoundEnded emitted and observation settled once. */
        COMPLETED,
        /** Safety limit reached without fabricating a round outcome. */
        ABORTED
    }
    /** Validates a boundary.
     * @throws NullPointerException if context or kind is null
     * @throws IllegalArgumentException if event time precedes the round
     */
    public RoundLifecycle {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(kind, "kind");
        if (tickIndex < context.startTick()) throw new IllegalArgumentException("Boundary precedes round");
    }
}
