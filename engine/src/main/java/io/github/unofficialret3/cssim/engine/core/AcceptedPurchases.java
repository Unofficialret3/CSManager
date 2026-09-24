package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.economy.Purchase;
import java.util.*;

/** Committed purchases in authored order, recorded in canonical team order per round.
 * @param context originating buy barrier
 * @param team persistent purchasing team
 * @param purchases exact accepted requests; prices resolve from the frozen rules/catalog
 */
public record AcceptedPurchases(RoundContext context,TeamId team,List<Purchase> purchases) {
    /** Copies input and validates the context team.
     * @throws NullPointerException if an argument or purchase is null
     * @throws IllegalArgumentException if team is absent from context
     */
    public AcceptedPurchases {
        Objects.requireNonNull(context);Objects.requireNonNull(team);purchases=List.copyOf(purchases);
        context.sides().sideOf(team);
    }
}
