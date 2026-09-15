package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Throw a smoke grenade at {@code zone} right now (roadmap H4) — a one-shot action,
 * not a "go there and stay" commitment like {@link Push}/{@link Hold}: {@code
 * TacticalAi} clears it the instant it's executed, so the very next tick re-decides
 * normally rather than holding it for {@code COMMIT_TICKS}. Deliberately not a
 * {@link ZoneObjective} — a player already committed to {@code Push(zone)} shouldn't
 * get {@code TacticalAi}'s hysteresis bonus toward throwing smoke at that same zone
 * just because the zone happens to match; those are different decisions.
 *
 * @param zone the zone to throw at — the site nearer to the thrower right now
 */
public record ThrowSmoke(ZoneId zone) implements TacticalAction {
}
