package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.GridPosition;

/**
 * Throw a flashbang at {@code zone} right now (roadmap H4) — same one-shot shape as
 * {@link ThrowSmoke}: not a {@link ZoneObjective}, cleared by {@code TacticalAi} the
 * instant it's executed rather than held for {@code COMMIT_TICKS}.
 *
 * @param zone tactical zone containing the target
 * @param target selected landing cell; null resolves to the zone center for legacy callers
 */
public record ThrowFlash(ZoneId zone, GridPosition target) implements TacticalAction {
    /**
     * Creates a zone-center throw for existing callers.
     * @param zone destination zone
     */
    public ThrowFlash(ZoneId zone) { this(zone, null); }
}
