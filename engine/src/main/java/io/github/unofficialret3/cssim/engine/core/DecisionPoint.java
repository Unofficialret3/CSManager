package io.github.unofficialret3.cssim.engine.core;

/**
 * A point in the match where the engine pauses and needs an external decision before it
 * can continue (roadmap 1.9) — the architectural seam that will eventually let a human
 * or an IGL-AI choose a tactic at round start, without the engine caring which.
 *
 * Sealed for the same reason as {@link Event}: every new kind must be added to
 * {@code permits}, forcing every {@link Controller} implementation's exhaustive switch
 * to handle it, instead of silently ignoring a decision point it doesn't recognize.
 *
 * {@link MapVetoStart} and {@link SideChoiceStart} (J-07, roadmap J4) are series-veto
 * barriers, pending only before the first map of a series begins.
 */
public sealed interface DecisionPoint permits MatchStart, RoundStart, BuyStart, MapVetoStart, SideChoiceStart {
}
