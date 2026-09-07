package io.github.unofficialret3.cssim.engine.core;

/**
 * Marks that the match advanced by one tick. Emitted once per {@link Engine#advanceOneTick()}
 * call — the only event type that can be produced before any of players/map/combat exist.
 *
 * @param tickIndex the tick this event represents, i.e. {@link MatchState#tickIndex()}
 *                  at the moment of emission
 */
public record Tick(int tickIndex) implements Event {
}
