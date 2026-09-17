package io.github.unofficialret3.cssim.engine.core;

/**
 * The decision point at the start of a round (roadmap I, P2): each team must submit
 * exactly one {@link Decision}, via {@link Engine#submit(Side, Decision)}, before the
 * round can begin. Content-free until Block I's P3 attaches real tactic selection to
 * it — today it is resolved the same way {@link MatchStart} is, with {@link Acknowledge}.
 *
 * @param roundIndex zero-based index of this round within the match (always {@code 0}
 *                    until Block I's P9 exercises more than one round)
 */
public record RoundStart(int roundIndex) implements DecisionPoint {
}
