package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/** Identity and clock origin of a round in the shared-owner lifecycle.
 * @param mapIndex zero-based setup pool index
 * @param roundIndex zero-based round index within the selected map
 * @param startTick global tick at preparation, unchanged while awaiting input
 * @param sides persistent team-to-side assignment
 */
public record RoundContext(int mapIndex, int roundIndex, int startTick, SideAssignment sides) {
    /** Validates context before it can identify accepted inputs.
     * @throws NullPointerException if sides is null
     * @throws IllegalArgumentException if an index or tick is negative
     */
    public RoundContext {
        Objects.requireNonNull(sides, "sides");
        if (mapIndex < 0 || roundIndex < 0 || startTick < 0)
            throw new IllegalArgumentException("Negative round context");
    }
}
