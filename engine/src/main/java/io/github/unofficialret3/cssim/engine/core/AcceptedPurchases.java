package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.economy.Purchase;
import java.util.*;

/** Committed purchases in authored order, recorded in canonical team order per round.
 * @param context originating buy barrier
 * @param team persistent purchasing team
 * @param purchases exact accepted requests; prices resolve from the frozen rules/catalog
 * @param origin whether this batch came from the cached recommendation or an explicit override;
 *               replay always reexecutes the resolved {@code purchases} directly, never by
 *               re-deriving them from {@code origin} and a later planner implementation
 */
public record AcceptedPurchases(RoundContext context,TeamId team,List<Purchase> purchases,Origin origin) {
    /** Distinguishes reporting/explainability provenance; never affects replay, which always
     * reexecutes the resolved {@link #purchases()} list itself. */
    public enum Origin {
        /** Accepted the engine's cached buy-planner recommendation as-is. */ RECOMMENDED,
        /** A team's own explicit allocation, overriding any recommendation. */ OVERRIDE
    }
    /** Copies input and validates the context team.
     * @throws NullPointerException if an argument or purchase is null
     * @throws IllegalArgumentException if team is absent from context
     */
    public AcceptedPurchases {
        Objects.requireNonNull(context);Objects.requireNonNull(team);Objects.requireNonNull(origin);purchases=List.copyOf(purchases);
        context.sides().sideOf(team);
    }
}
