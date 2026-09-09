package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Push toward {@code zone} — a just-recorded killer's believed position — after a
 * teammate died (roadmap F1/F2's {@code Trade(mate)}). A candidate only when a fresh
 * {@code InfoSource.DEATH_INFO} belief exists, which every living teammate already
 * receives for free ({@code Perception.recordDeath}) — the target zone comes from that
 * belief, but whether to actually *prioritize* chasing it over every other eligible
 * option is scored, not automatic; see {@code engine.combat.Trade}'s own class doc for
 * the eligibility-mechanic/decision split this deliberately preserves. Executed
 * identically to {@link Push}/{@link Hold}/{@link Rotate}/{@link Fallback}: this record
 * exists to self-document *why* the player is heading to {@code zone}, not because the
 * movement differs.
 *
 * @param zone the believed killer's zone to push toward
 */
public record Trade(ZoneId zone) implements TacticalAction, ZoneObjective {
}
