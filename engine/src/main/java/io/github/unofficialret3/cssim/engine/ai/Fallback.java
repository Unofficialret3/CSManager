package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Retreat to {@code zone} — always the player's own immediately-previous zone, never
 * spawn — because their health dropped below {@link TacticalAi#FALLBACK_HEALTH_FRACTION}
 * (roadmap F1). Breaking the current sideline/angle is a deliberate, re-triggerable
 * decision here, not a raw reflex; see this class's DECISIONS.md entry for why this
 * name was reserved rather than reused for the earlier one-shot {@code DisengageAi}
 * reflex it now replaces. Executed identically to {@link Push}/{@link Hold}/
 * {@link Rotate}/{@link Trade}: this record exists to self-document *why* the player is
 * heading to {@code zone}, not because the movement differs.
 *
 * @param zone the zone to fall back to
 */
public record Fallback(ZoneId zone) implements TacticalAction {
}
