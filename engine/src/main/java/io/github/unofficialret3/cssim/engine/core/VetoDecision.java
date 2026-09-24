package io.github.unofficialret3.cssim.engine.core;

/** A team's response to a pending {@link MapVetoStart} barrier (J-07, roadmap J4 &#167;9)
 * — mirrors {@link io.github.unofficialret3.cssim.engine.core.BuyDecision}'s
 * accept-or-override duality for the veto barrier's own typed journal contract.
 */
public sealed interface VetoDecision permits AcceptVetoRecommendation, ExplicitMapChoice {
}
