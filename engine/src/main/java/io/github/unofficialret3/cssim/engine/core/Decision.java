package io.github.unofficialret3.cssim.engine.core;

/**
 * A {@link Controller}'s response to a {@link DecisionPoint} (roadmap 1.9). Sealed like
 * {@link DecisionPoint} and {@link Event}, for the same exhaustiveness reason.
 *
 * {@link Acknowledge} carries no content — the response to {@link MatchStart}, and a
 * round-scoped side's way of declining to choose a gameplan (roadmap I, P2 behavior,
 * unchanged). {@link GameplanChoice} (roadmap I, P8b) is the first decision with real
 * content: a team's chosen gameplan, flattened to per-player zone objectives.
 */
public sealed interface Decision permits Acknowledge, GameplanChoice {
}
