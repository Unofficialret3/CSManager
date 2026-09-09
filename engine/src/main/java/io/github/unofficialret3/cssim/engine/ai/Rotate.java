package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Switch objectives to {@code zone} — the other bomb site — because a belief places an
 * enemy there and my current site looks quiet (roadmap F1). Executed identically to
 * {@link Push}/{@link Hold}/{@link Fallback}/{@link Trade}: this record exists to
 * self-document *why* the player is heading to {@code zone}, not because the movement
 * differs.
 *
 * @param zone the zone to rotate to
 */
public record Rotate(ZoneId zone) implements TacticalAction {
}
