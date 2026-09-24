package io.github.unofficialret3.cssim.engine.core;

/**
 * A persistent team's response to a pending {@link BuyStart} barrier (J-05, roadmap J2
 * &#167;7) — mirrors {@link Decision}'s {@link Acknowledge}/{@link GameplanChoice} duality
 * for the buy barrier's own typed journal contract (see {@link AcceptedPurchases}).
 * {@link AcceptBuyRecommendation} accepts the engine's cached {@code BuyPlanner}
 * suggestion for this context; {@link ExplicitPurchases} names the team's own validated
 * allocation instead. Not a {@link Decision}: buy and tactic barriers use separate
 * protocols, per {@link AcceptedPurchases}'s own documented scope.
 */
public sealed interface BuyDecision permits AcceptBuyRecommendation, ExplicitPurchases {
}
