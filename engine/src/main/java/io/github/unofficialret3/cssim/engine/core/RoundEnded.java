package io.github.unofficialret3.cssim.engine.core;

/**
 * The round ended (roadmap 1.2).
 *
 * @param tickIndex the tick this happened on
 * @param outcome   the winning side and why the round ended
 */
public record RoundEnded(int tickIndex, RoundOutcome outcome) implements Event {
}
