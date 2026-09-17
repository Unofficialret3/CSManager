package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/**
 * The information a {@link Controller} is permitted to read at a round decision point
 * (roadmap I, P2) — deliberately content-free today: no {@link RoundState}, no mutable
 * {@link Player} reference, no opponent decision. Block I's P5 grows this into the
 * IGL's real restricted own-team/opponent-memory view; this type exists now so that
 * growth is additive, not an interface break.
 *
 * @param side       which team this view was built for
 * @param roundIndex the round this view applies to
 */
public record RoundDecisionView(Side side, int roundIndex) {

    /**
     * Validates a view.
     *
     * @throws NullPointerException if {@code side} is null
     */
    public RoundDecisionView {
        Objects.requireNonNull(side, "side");
    }
}
