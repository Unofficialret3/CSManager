package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Step to the boundary of {@code intoZone}, hold briefly, then return to
 * {@code fromZone} (roadmap F1) — triggered when {@code BeliefState.stillUnaccounted}
 * says this player has essentially no confident read on anyone (E4's own Javadoc
 * reserved that number for exactly this decision). {@code intoZone} is one of
 * {@code fromZone}'s {@code GridMap#zoneNeighbors}. Unlike the other actions, this one
 * has its own multi-phase lifecycle (go out, hold, return) tracked by
 * {@link TacticalAi}, not just a single path assignment.
 *
 * @param fromZone the zone to return to once the peek ends
 * @param intoZone the neighboring zone being peeked into
 */
public record Peek(ZoneId fromZone, ZoneId intoZone) implements TacticalAction {
}
