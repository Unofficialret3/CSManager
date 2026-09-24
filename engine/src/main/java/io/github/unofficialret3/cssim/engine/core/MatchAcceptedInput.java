package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/** Committed tactic input identified by persistent team and round, in canonical team order.
 * Buy and veto phases will use their own typed journal contracts when implemented.
 * @param context originating round
 * @param team submitting persistent team
 * @param decision resolved tactic decision, including cached recommendation acceptance
 */
public record MatchAcceptedInput(RoundContext context, TeamId team, Decision decision) {
    /** Validates the team against the context.
     * @throws NullPointerException if any input is null
     * @throws IllegalArgumentException if the team is absent from the round
     */
    public MatchAcceptedInput {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(decision, "decision");
        context.sides().sideOf(team);
    }
}
