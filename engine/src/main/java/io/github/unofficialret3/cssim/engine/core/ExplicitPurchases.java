package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.economy.Purchase;
import java.util.List;
import java.util.Objects;

/**
 * A team's own validated allocation at the current {@link BuyStart} barrier, overriding
 * the engine's cached buy-planner recommendation.
 *
 * @param purchases exact requested purchases; prices resolve from the frozen rules/catalog
 */
public record ExplicitPurchases(List<Purchase> purchases) implements BuyDecision {
    /** Copies the purchase list.
     * @throws NullPointerException if purchases or an element is null
     */
    public ExplicitPurchases {
        purchases = List.copyOf(purchases);
    }
}
