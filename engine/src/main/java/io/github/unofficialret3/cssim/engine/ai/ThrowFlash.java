package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Throw a flashbang at {@code zone} right now (roadmap H4) — same one-shot shape as
 * {@link ThrowSmoke}: not a {@link ZoneObjective}, cleared by {@code TacticalAi} the
 * instant it's executed rather than held for {@code COMMIT_TICKS}.
 *
 * @param zone the zone to throw at — the site nearer to the thrower right now
 */
public record ThrowFlash(ZoneId zone) implements TacticalAction {
}
