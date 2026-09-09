package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Retreat to {@code zone} — always the player's own immediately-previous zone, never
 * spawn — a candidate whenever zone history exists, scored against every other eligible
 * option via {@link Consideration}s like {@code HealthUrgencyConsideration} (roadmap
 * F1/F2). Breaking the current sideline/angle is a deliberate decision here, not a raw
 * reflex or an automatic win the instant health drops low; see this class's
 * DECISIONS.md entry for why this name was reserved rather than reused for the earlier
 * one-shot {@code DisengageAi} reflex it replaces. Executed identically to
 * {@link Push}/{@link Hold}/{@link Rotate}/{@link Trade}: this record exists to
 * self-document *why* the player is heading to {@code zone}, not because the movement
 * differs.
 *
 * @param zone the zone to fall back to
 */
public record Fallback(ZoneId zone) implements TacticalAction, ZoneObjective {
}
