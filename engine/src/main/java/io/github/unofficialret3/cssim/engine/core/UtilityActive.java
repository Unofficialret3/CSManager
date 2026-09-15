package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * A spatial utility (smoke, molotov) finished landing/blooming and is now active
 * (roadmap Block H) — emitted exactly once, at the tick it transitions, not repeated
 * every tick it stays active. Not used for {@link UtilityKind#FLASH}, which has no
 * standing zone of its own; see {@link PlayerBlinded}.
 *
 * @param tickIndex the tick this happened on
 * @param kind      which grenade type
 * @param zone      the zone it's centered in, or {@code null} if that cell isn't part
 *                   of any named zone
 * @param ticksLeft how many ticks it will stay active from this point
 */
public record UtilityActive(int tickIndex, UtilityKind kind, ZoneId zone, int ticksLeft) implements Event {
}
