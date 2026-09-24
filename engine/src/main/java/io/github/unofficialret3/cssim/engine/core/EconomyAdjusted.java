package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.economy.LedgerEntry;
import java.util.Objects;

/** One committed balance change in the shared event stream.
 * @param tickIndex global event tick
 * @param entry complete accounting attribution
 */
public record EconomyAdjusted(int tickIndex,LedgerEntry entry) implements Event {
    /** Validates event time and payload.
     * @throws NullPointerException if entry is null
     * @throws IllegalArgumentException if event time precedes its round
     */
    public EconomyAdjusted {
        Objects.requireNonNull(entry);
        if(tickIndex<entry.context().startTick()) throw new IllegalArgumentException("Event precedes round");
    }
}
