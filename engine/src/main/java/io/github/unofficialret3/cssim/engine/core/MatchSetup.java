package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;

/**
 * The static input side of the engine's pure function (MatchSetup, Seed) -> EventStream
 * (roadmap 1.1/1.2). Deliberately minimal for A3 — no roster/economy/round rules exist
 * yet, so mapId is the only field. Seed is NOT nested here; Engine takes it as a sibling
 * constructor parameter, matching the roadmap's own (MatchSetup, Seed) signature.
 *
 * @param mapId the map this match is played on (roadmap 1.10: threaded everywhere from day one)
 */
public record MatchSetup(MapId mapId) {
}
