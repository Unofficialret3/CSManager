package io.github.unofficialret3.cssim.engine.core;

/**
 * The result of a finished round.
 *
 * @param winner the side that won
 * @param reason why the round ended
 */
public record RoundOutcome(Side winner, RoundEndReason reason) {
}
