package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * True when the bomb's coarse state exactly matches {@code state} (roadmap I, P6/§7.1's
 * "known bomb state") — a publicly-known fact in this model, never {@link
 * TriState#UNKNOWN}.
 *
 * @param state the state to compare against
 */
public record BombStateIs(BombStateSummary state) implements CallPredicate {

    /**
     * Validates the target state.
     *
     * @throws NullPointerException if {@code state} is null
     */
    public BombStateIs {
        Objects.requireNonNull(state, "state");
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return view.bombState() == state ? TriState.TRUE : TriState.FALSE;
    }
}
