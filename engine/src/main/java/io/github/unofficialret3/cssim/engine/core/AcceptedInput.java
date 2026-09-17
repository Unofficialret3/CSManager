package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/**
 * One committed entry in a round-aware match's canonical input journal (roadmap I, P2)
 * — the record that makes replay possible as {@code RoundSetup + seed + journal},
 * instead of just a seed. Appended only once a {@link RoundStart} decision's two-team
 * barrier fully resolves: never for a rejected, duplicate, or partially-buffered
 * submission.
 *
 * @param roundIndex the round this input belongs to
 * @param side        which team submitted this decision
 * @param decision    the committed decision
 */
public record AcceptedInput(int roundIndex, Side side, Decision decision) {

    /**
     * Validates an accepted input.
     *
     * @throws NullPointerException if {@code side} or {@code decision} is null
     */
    public AcceptedInput {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(decision, "decision");
    }
}
