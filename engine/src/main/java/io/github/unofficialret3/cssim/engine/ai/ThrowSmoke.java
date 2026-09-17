package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.GridPosition;

/**
 * Throw a smoke grenade at {@code zone} right now (roadmap H4) — a one-shot action,
 * not a "go there and stay" commitment like {@link Push}/{@link Hold}: {@code
 * TacticalAi} clears it the instant it's executed, so the very next tick re-decides
 * normally rather than holding it for {@code COMMIT_TICKS}. Deliberately not a
 * {@link ZoneObjective} — a player already committed to {@code Push(zone)} shouldn't
 * get {@code TacticalAi}'s hysteresis bonus toward throwing smoke at that same zone
 * just because the zone happens to match; those are different decisions.
 *
 * @param zone tactical zone containing the target
 * @param target selected landing cell; null resolves to the zone center for legacy callers
 */
public record ThrowSmoke(ZoneId zone, GridPosition target) implements TacticalAction {
    /**
     * Creates a zone-center throw for existing callers.
     * @param zone destination zone
     */
    public ThrowSmoke(ZoneId zone) { this(zone, null); }
}
